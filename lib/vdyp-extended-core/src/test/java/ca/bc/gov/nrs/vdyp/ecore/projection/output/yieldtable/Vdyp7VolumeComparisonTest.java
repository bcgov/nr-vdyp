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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ca.bc.gov.nrs.api.helpers.ResultYieldTable;
import ca.bc.gov.nrs.vdyp.ecore.io.read.ParamsReader;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionRunner;
import ca.bc.gov.nrs.vdyp.ecore.utils.ParameterNames;

/**
 * VDYP-1081: projects polygons that diverged from VDYP7 and compares the projected stand and species volumes with VDYP7
 * output for the same input. Each data set is a folder under {@value #RESOURCE_ROOT} holding the HCSV input
 * ({@code polygons.csv}, {@code layers.csv}), the VDYP7Console parameters ({@code parms.txt}) and the VDYP7 yield table
 * produced from them ({@code vdyp7-yield-table.csv}).
 * <ul>
 * <li>{@code vdyp-1081}: polygons whose forward growth reaches the quadratic-mean-diameter limit, or whose species
 * trees-per-hectare split is decided by partial species dynamics (GRSPpart). These diverged by more than 1% until
 * VGROW1's BAnewMax and GRSPpart's BANEW(I) were evaluated with the ratio first, as VDYP7 does, and GRSPpart's species
 * basal area fractions (FR) were taken from the basal areas at the start of the growth period.</li>
 * <li>{@code vdyp-1081-decay-age}: coastal polygons whose primary genus has no age, so the layer age comes from another
 * species. Net decay volumes (and the waste and breakage volumes after them) were up to 25% high until EMP093 was given
 * the layer breast height age VDYP7 uses: the age record VRI_CHK and FIP_GETL chose in the start stages, and the
 * species VPRIME1 ranked primary during forward growth.</li>
 * </ul>
 */
class Vdyp7VolumeComparisonTest {

	private static final String RESOURCE_ROOT = "/test-data/vdyp7-comparison/";

	/** Cells that differ by more than this percentage, and by more than {@link #ABSOLUTE_FLOOR}, are reported. */
	private static final double TOLERANCE_PCT = 1.0;

	/** Differences at or below this absolute value (m³/ha) are ignored, so near-zero volumes do not dominate. */
	private static final double ABSOLUTE_FLOOR = 0.05;

	private static final String[] VOLUME_TYPES = { "WS", "CU", "D", "DW", "DWB" };
	private static final int MAX_SPECIES = 6;

	@ParameterizedTest
	@ValueSource(strings = { "vdyp-1081", "vdyp-1081-decay-age" })
	void projectedVolumesMatchVdyp7(String dataSet) throws Exception {
		Parameters params = new Parameters();
		try (
				var parms = new BufferedReader(
						new InputStreamReader(resource(dataSet, "parms.txt"), StandardCharsets.UTF_8)
				)
		) {
			ParamsReader.parseParameters(params, parms.lines());
		}

		ResultYieldTable vdyp7Table;
		try (var vdyp7 = new InputStreamReader(resource(dataSet, "vdyp7-yield-table.csv"), StandardCharsets.UTF_8)) {
			vdyp7Table = new ResultYieldTable(vdyp7);
		}

		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, dataSet, params, false);
				var polygons = resource(dataSet, "polygons.csv"); var layers = resource(dataSet, "layers.csv")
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

			assertThat(findVolumeMismatches(vdyp7Table, new ResultYieldTable(new StringReader(vdyp8Csv))), empty());
		}
	}

	private InputStream resource(String dataSet, String name) {
		var path = RESOURCE_ROOT + dataSet + "/" + name;
		var stream = getClass().getResourceAsStream(path);
		if (stream == null) {
			throw new IllegalStateException("Missing test resource " + path);
		}
		return stream;
	}

	private static List<String> volumeColumns() {
		List<String> columns = new ArrayList<>();
		for (String type : VOLUME_TYPES) {
			columns.add("PRJ_VOL_" + type);
		}
		for (int sp = 1; sp <= MAX_SPECIES; sp++) {
			for (String type : VOLUME_TYPES) {
				columns.add("PRJ_SP" + sp + "_VOL_" + type);
			}
		}
		return columns;
	}

	private static List<String> findVolumeMismatches(ResultYieldTable vdyp7Table, ResultYieldTable vdyp8Table) {
		List<String> mismatches = new ArrayList<>();
		List<String> columns = volumeColumns();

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
