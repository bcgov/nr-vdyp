package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.api.helpers.ResultYieldTable;
import ca.bc.gov.nrs.vdyp.ecore.io.read.ParamsReader;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.utils.ParameterNames;
import ca.bc.gov.nrs.vdyp.sindex.Sindxdll;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;

/**
 * Regression test for the Spruce site curve remapping (VDYP-732, Discrepancy-SpeciesVolumes Groups A and B).
 * <p>
 * VDYP7 replaces the SINDEX default Spruce curves 85 and 112 with curve 106 (SI_SW_GOUDIE_NATAC) at start up. VDYP8
 * used to require each caller to set up this remapping before projecting. The backend and batch services did so, but
 * any other caller of {@link ProjectionRunner} (for example a test harness) silently projected interior Spruce with the
 * plantation curve 112, which changed the site index, the dominant height and the volumes.
 * <p>
 * This test runs {@link ProjectionRunner} directly, without any site curve set up, and checks the result against the
 * VDYP7 yield table for two interior Spruce-leading polygons from the ticket:
 * <ul>
 * <li>11326802 (MS, SX 97%, age 80): the site index is computed from height and age. Curve 112 gives 8.64, VDYP7 gives
 * 9.12.</li>
 * <li>14331946 (SBS, SX 50.1%, age 1, site index 20): the dominant height is computed from the site index. At age 14
 * curve 112 gives 2.25 m, VDYP7 gives 1.34 m.</li>
 * </ul>
 */
class SpruceSiteCurveRemapRegressionTest {

	private static final String RESOURCE_BASE = "/test-data/spruce-site-curve-remap/";

	/** Site index and dominant height come straight from the curve, so they must match VDYP7 closely. */
	private static final double CURVE_TOLERANCE = 0.0001;

	/** VDYP8 volumes still differ slightly from VDYP7 late in the projection (Group C), so allow 1%. */
	private static final double VOLUME_TOLERANCE_PCT = 1.0;

	private static final List<String> CURVE_COLUMNS = List.of("PRJ_SITE_INDEX", "PRJ_DOM_HT");

	private static final List<String> VOLUME_COLUMNS = List
			.of("PRJ_VOL_WS", "PRJ_VOL_CU", "PRJ_VOL_D", "PRJ_VOL_DW", "PRJ_VOL_DWB");

	@Test
	void testInteriorSprucePolygonsUseVdyp7CurveWithoutSetUp() throws Exception {

		// Guard: the polygons only exercise the remapping while SINDEX itself still defaults interior Spruce to the
		// plantation curve.
		assertThat(Sindxdll.DefCurve(Sindxdll.SpecRemap("SX", 'D')), is(SiteIndexEquation.SI_SW_GOUDIE_PLAAC));

		var vdyp7Table = new ResultYieldTable(
				new InputStreamReader(resource("vdyp7-yield-table.csv"), StandardCharsets.UTF_8)
		);

		var parameters = new Parameters();
		try (
				var reader = new BufferedReader(
						new InputStreamReader(resource("parameters.txt"), StandardCharsets.UTF_8)
				)
		) {
			ParamsReader.parseParameters(parameters, reader.lines());
		}

		ResultYieldTable vdyp8Table;
		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "SpruceRemap", parameters, false);
				var polygons = resource("polygons.csv"); var layers = resource("layers.csv")
		) {
			// Deliberately no site curve initialisation: ProjectionRunner must apply the VDYP7 curves by itself.
			runner.run(
					Map.of(
							ParameterNames.HCSV_POLYGON_INPUT_DATA, polygons, ParameterNames.HCSV_LAYERS_INPUT_DATA,
							layers
					)
			);

			try (var yieldTable = runner.getContext().getYieldTables().get(0).getAsStream()) {
				vdyp8Table = new ResultYieldTable(
						new StringReader(new String(yieldTable.readAllBytes(), StandardCharsets.UTF_8))
				);
			}
		}

		var mismatches = compare(vdyp7Table, vdyp8Table);
		assertThat("Differences from VDYP7:\n" + String.join("\n", mismatches), mismatches, empty());
	}

	private List<String> compare(ResultYieldTable vdyp7Table, ResultYieldTable vdyp8Table) {
		var mismatches = new ArrayList<String>();

		assertThat(vdyp7Table.keySet(), is(Set.of("11326802", "14331946")));

		vdyp7Table.forEach((featureId, layers) -> layers.forEach((layerId, years) -> years.forEach((year, vdyp7Row) -> {
			var where = String.format("[featureId=%s layerId=%s year=%s]", featureId, layerId, year);

			var vdyp8Row = vdyp8Table.getOrDefault(featureId, Map.of()).getOrDefault(layerId, Map.of()).get(year);
			if (vdyp8Row == null) {
				mismatches.add(where + " missing from the VDYP8 yield table");
				return;
			}

			for (var column : CURVE_COLUMNS) {
				compareColumn(where, column, vdyp7Row.get(column), vdyp8Row.get(column), mismatches, (v7, v8) -> {
					double diff = Math.abs(v7 - v8);
					return diff > CURVE_TOLERANCE ? String.format("differs by %.5f", diff) : null;
				});
			}
			for (var column : VOLUME_COLUMNS) {
				compareColumn(where, column, vdyp7Row.get(column), vdyp8Row.get(column), mismatches, (v7, v8) -> {
					if (v7 == 0.0 && v8 == 0.0) {
						return null;
					}
					double diffPct = Math.abs(v7 - v8) / Math.max(Math.abs(v7), Math.abs(v8)) * 100.0;
					return diffPct > VOLUME_TOLERANCE_PCT ? String.format("differs by %.2f%%", diffPct) : null;
				});
			}
		})));

		return mismatches;
	}

	private interface Difference {
		/** @return a description of the difference, or null if the values are close enough. */
		String describe(double vdyp7, double vdyp8);
	}

	private static void compareColumn(
			String where, String column, String vdyp7Value, String vdyp8Value, List<String> mismatches,
			Difference difference
	) {
		boolean vdyp7Blank = vdyp7Value == null || vdyp7Value.isBlank();
		boolean vdyp8Blank = vdyp8Value == null || vdyp8Value.isBlank();

		if (vdyp7Blank || vdyp8Blank) {
			if (vdyp7Blank != vdyp8Blank) {
				mismatches.add(String.format("%s %s: vdyp7='%s' vdyp8='%s'", where, column, vdyp7Value, vdyp8Value));
			}
			return;
		}

		double vdyp7 = Double.parseDouble(vdyp7Value.trim());
		double vdyp8 = Double.parseDouble(vdyp8Value.trim());
		var description = difference.describe(vdyp7, vdyp8);
		if (description != null) {
			mismatches.add(String.format("%s %s: vdyp7=%.5f vdyp8=%.5f %s", where, column, vdyp7, vdyp8, description));
		}
	}

	private InputStream resource(String name) {
		var stream = getClass().getResourceAsStream(RESOURCE_BASE + name);
		assertThat("resource " + name, stream != null, is(true));
		return stream;
	}
}
