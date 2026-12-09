package ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.api.helpers.ResultYieldTable;
import ca.bc.gov.nrs.vdyp.ecore.io.read.ParamsReader;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionRunner;
import ca.bc.gov.nrs.vdyp.ecore.utils.ParameterNames;

/**
 * Projects polygons whose leading or secondary SP0 has no site information on input and compares the yield table with
 * VDYP7 output for the same input. The data set in {@value #RESOURCE_DIR} holds the HCSV input ({@code polygons.csv},
 * {@code layers.csv}), the VDYP7Console parameters ({@code parms.txt}) and the VDYP7 yield table produced from them
 * ({@code vdyp7-yield-table.csv}).
 * <p>
 * The site index and the secondary species height of the rows before the first year with yields differed (or were
 * blank) until the yield table looked up the projected dominant species at the first year yields are valid before
 * generating its rows, as VDYP7's lcl_GenerateYieldTable does. That lookup fills in the site information of the
 * dominant SP0.
 * <p>
 * Only the site columns are compared: the site index, the dominant height and the secondary species height.
 */
class SiteInfoBeforeYieldsComparisonTest {

	private static final String RESOURCE_DIR = "/test-data/vdyp7-comparison/site-info-before-yields/";

	/** Cells that differ by more than this percentage, and by more than {@link #ABSOLUTE_FLOOR}, are reported. */
	private static final double TOLERANCE_PCT = 1.0;

	/** Differences at or below this absolute value are ignored, so near-zero values do not dominate. */
	private static final double ABSOLUTE_FLOOR = 0.05;

	private static final List<String> SITE_COLUMNS = List.of("PRJ_SITE_INDEX", "PRJ_DOM_HT", "PRJ_SCND_HT");

	@Test
	void siteInformationMatchesVdyp7() throws Exception {
		Parameters params = new Parameters();
		try (var parms = new BufferedReader(new InputStreamReader(resource("parms.txt"), StandardCharsets.UTF_8))) {
			ParamsReader.parseParameters(params, parms.lines());
		}

		ResultYieldTable vdyp7Table;
		try (var vdyp7 = new InputStreamReader(resource("vdyp7-yield-table.csv"), StandardCharsets.UTF_8)) {
			vdyp7Table = new ResultYieldTable(vdyp7);
		}

		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "site-info-before-yields", params, false);
				var polygons = resource("polygons.csv"); var layers = resource("layers.csv")
		) {
			runner.run(
					Map.of(
							ParameterNames.HCSV_POLYGON_INPUT_DATA, polygons, ParameterNames.HCSV_LAYERS_INPUT_DATA,
							layers
					)
			);

			String vdyp8Csv;
			try (var yieldTable = runner.getContext().getYieldTables().get(0).getAsStream()) {
				vdyp8Csv = new String(yieldTable.readAllBytes(), StandardCharsets.UTF_8);
			}

			assertThat(findMismatches(vdyp7Table, new ResultYieldTable(new StringReader(vdyp8Csv))), empty());
		}
	}

	private InputStream resource(String name) {
		var path = RESOURCE_DIR + name;
		var stream = getClass().getResourceAsStream(path);
		if (stream == null) {
			throw new IllegalStateException("Missing test resource " + path);
		}
		return stream;
	}

	private static List<String> findMismatches(ResultYieldTable vdyp7Table, ResultYieldTable vdyp8Table) {
		List<String> mismatches = new ArrayList<>();
		List<String> columns = SITE_COLUMNS;

		for (var featureEntry : vdyp7Table.entrySet()) {
			String featureId = featureEntry.getKey();
			var vdyp8Layers = vdyp8Table.get(featureId);
			if (vdyp8Layers == null) {
				mismatches.add("VDYP8 is missing featureId " + featureId);
				continue;
			}

			for (var layerEntry : featureEntry.getValue().entrySet()) {
				String layerId = layerEntry.getKey();
				var vdyp8Years = vdyp8Layers.get(layerId);
				if (vdyp8Years == null) {
					mismatches.add("VDYP8 is missing featureId " + featureId + " layer " + layerId);
					continue;
				}

				for (var yearEntry : layerEntry.getValue().entrySet()) {
					String year = yearEntry.getKey();
					var vdyp7Row = yearEntry.getValue();
					var vdyp8Row = vdyp8Years.get(year);
					if (vdyp8Row == null) {
						mismatches
								.add("VDYP8 is missing featureId " + featureId + " layer " + layerId + " year " + year);
						continue;
					}

					for (String column : columns) {
						String v7 = vdyp7Row.getOrDefault(column, "").trim();
						String v8 = vdyp8Row.getOrDefault(column, "").trim();
						String where = String.format("[%s L%s %s] %s", featureId, layerId, year, column);

						if (v7.isEmpty() || v8.isEmpty()) {
							if (v7.isEmpty() != v8.isEmpty()) {
								mismatches.add(String.format("%s: vdyp7='%s' vdyp8='%s'", where, v7, v8));
							}
							continue;
						}

						double d7 = Double.parseDouble(v7);
						double d8 = Double.parseDouble(v8);
						double diff = Math.abs(d7 - d8);
						double base = Math.max(Math.abs(d7), Math.abs(d8));
						if (diff > ABSOLUTE_FLOOR && diff / base * 100.0 > TOLERANCE_PCT) {
							mismatches.add(
									String.format(
											"%s: vdyp7=%.5f vdyp8=%.5f diff=%.2f%%", where, d7, d8, diff / base * 100.0
									)
							);
						}
					}
				}
			}
		}
		return mismatches;
	}
}
