package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.opencsv.CSVReader;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.UtilizationClassSet;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.UtilizationParameter;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.utils.ParameterNames;

class ITProjectionRunner {

	private enum Failure {
		NONE, YIELD_TABLE, UNEXPECTED
	}

	@ParameterizedTest
	@EnumSource(Failure.class)
	void vdyp1453YieldTableFailurePreservesOtherPolygonsInChunk(Failure failure) throws Exception {
		var parameters = new Parameters().yearStart(2013).yearEnd(2014)
				.outputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON)
				.addExcludedExecutionOptionsItem(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES);

		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "VDYP-1453", parameters, false);
				InputStream polygons = getClass().getResourceAsStream("/test-data/vdyp-1453/polygons.csv");
				InputStream layers = getClass().getResourceAsStream("/test-data/vdyp-1453/layers.csv")
		) {
			var streams = Map.of(
					ParameterNames.HCSV_POLYGON_INPUT_DATA, polygons, ParameterNames.HCSV_LAYERS_INPUT_DATA, layers
			);
			if (failure == Failure.NONE) {
				runner.run(streams);
			} else {
				// Keep real projection and output for the neighbours; fail only this polygon's yield generation.
				runner.run(streams, new RealComponentRunner() {
					@Override
					public void generateYieldTables(
							ProjectionContext context, Polygon polygon, PolygonProjectionState state
					) throws YieldTableGenerationException {
						if (polygon.getFeatureId() == 23116780L) {
							if (failure == Failure.YIELD_TABLE) {
								throw new YieldTableGenerationException(
										polygon.getFeatureId(), "VDYP-1453 regression failure"
								);
							}
							throw new IllegalStateException("VDYP-1453 regression failure");
						}
						super.generateYieldTables(context, polygon, state);
					}
				});
			}

			String errors;
			try (var errorStream = runner.getErrorStream()) {
				errors = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
			}
			assertEquals(
					failure == Failure.NONE ? 0L : 1L,
					errors.lines().filter(
							line -> line.contains("Polygon 23116780:") && line.contains("VDYP-1453 regression failure")
					).count(), errors
			);
			assertEquals(3, runner.getLastRunPolygonsSeen());
			assertEquals(3, runner.getLastRunPolygonsProcessed());
			assertEquals(0, runner.getLastRunPolygonsSkipped());

			try (
					var yieldStream = runner.getContext().getYieldTables().get(0).getAsStream();
					var csv = new CSVReader(new InputStreamReader(yieldStream, StandardCharsets.UTF_8))
			) {
				var header = List.of(csv.readNext());
				int featureIdColumn = header.indexOf("FEATURE_ID");
				assertTrue(featureIdColumn >= 0, header.toString());
				var rowsByPolygon = csv.readAll().stream()
						.collect(Collectors.groupingBy(row -> row[featureIdColumn], Collectors.counting()));
				var expectedRows = failure == Failure.NONE ? Map.of("13919428", 2L, "23116780", 2L, "23116781", 2L)
						: Map.of("13919428", 2L, "23116781", 2L);
				assertEquals(expectedRows, rowsByPolygon, errors);
			}
		}
	}

	private static final String UNKNOWN_AGE_POLYGONS = String.join(
			"\n", //
			"FEATURE_ID,MAP_ID,POLYGON_NUMBER,ORG_UNIT,TSA_NAME,TFL_NAME,INVENTORY_STANDARD_CODE,TSA_NUMBER,SHRUB_HEIGHT,SHRUB_CROWN_CLOSURE,SHRUB_COVER_PATTERN,HERB_COVER_TYPE_CODE,HERB_COVER_PCT,HERB_COVER_PATTERN_CODE,BRYOID_COVER_PCT,BEC_ZONE_CODE,CFS_ECOZONE,PRE_DISTURBANCE_STOCKABILITY,YIELD_FACTOR,NON_PRODUCTIVE_DESCRIPTOR_CD,BCLCS_LEVEL1_CODE,BCLCS_LEVEL2_CODE,BCLCS_LEVEL3_CODE,BCLCS_LEVEL4_CODE,BCLCS_LEVEL5_CODE,PHOTO_ESTIMATION_BASE_YEAR,REFERENCE_YEAR,PCT_DEAD,NON_VEG_COVER_TYPE_1,NON_VEG_COVER_PCT_1,NON_VEG_COVER_PATTERN_1,NON_VEG_COVER_TYPE_2,NON_VEG_COVER_PCT_2,NON_VEG_COVER_PATTERN_2,NON_VEG_COVER_TYPE_3,NON_VEG_COVER_PCT_3,NON_VEG_COVER_PATTERN_3,LAND_COVER_CLASS_CD_1,LAND_COVER_PCT_1,LAND_COVER_CLASS_CD_2,LAND_COVER_PCT_2,LAND_COVER_CLASS_CD_3,LAND_COVER_PCT_3",
			"22262616,093F031,49482966,DND,UNK,UNK,V,UNK,0.4,15,3,HE,10,3,,SBS,14,85,,,V,N,U,SL,SP,2024,2024,,,,,,,,,,,TC,100,,,,",
			"22263381,093F031,50462399,DND,UNK,UNK,V,UNK,1.2,15,3,HE,5,3,,SBS,14,85,,,V,T,U,TC,SP,2024,2024,,,,,,,,,,,TC,100,,,,",
			"22263497,093F031,49512929,DND,UNK,UNK,V,UNK,0.4,15,3,HE,10,3,,SBS,14,85,,,V,T,U,TC,SP,2024,2024,,,,,,,,,,,TC,100,,,,",
			"22264492,093F021,58021893,DND,UNK,UNK,V,UNK,0.5,10,3,HE,10,3,10,SBPS,14,85,,,V,T,U,TC,SP,2024,2024,,,,,,,,,,,TC,100,,,,",
			"22264784,093F032,62472327,DND,UNK,UNK,V,UNK,0.6,40,6,HE,40,6,,SBPS,14,85,,,V,N,U,SL,OP,2024,2024,,BR,1,1,,,,,,,SL,100,,,,",
			"22271652,093F031,46252136,DND,UNK,UNK,V,UNK,0.4,15,3,HE,40,6,,SBS,14,85,,,V,T,U,TC,OP,2024,2024,,,,,,,,,,,TC,100,,,,"
	);

	private static final String UNKNOWN_AGE_LAYERS = String.join(
			"\n", //
			"FEATURE_ID,TREE_COVER_LAYER_ESTIMATED_ID,MAP_ID,POLYGON_NUMBER,LAYER_LEVEL_CODE,VDYP7_LAYER_CD,LAYER_STOCKABILITY,FOREST_COVER_RANK_CODE,NON_FOREST_DESCRIPTOR_CODE,EST_SITE_INDEX_SPECIES_CD,ESTIMATED_SITE_INDEX,CROWN_CLOSURE,BASAL_AREA_75,STEMS_PER_HA_75,SPECIES_CD_1,SPECIES_PCT_1,SPECIES_CD_2,SPECIES_PCT_2,SPECIES_CD_3,SPECIES_PCT_3,SPECIES_CD_4,SPECIES_PCT_4,SPECIES_CD_5,SPECIES_PCT_5,SPECIES_CD_6,SPECIES_PCT_6,EST_AGE_SPP1,EST_HEIGHT_SPP1,EST_AGE_SPP2,EST_HEIGHT_SPP2,ADJ_IND,LOREY_HEIGHT_75,BASAL_AREA_125,WS_VOL_PER_HA_75,WS_VOL_PER_HA_125,CU_VOL_PER_HA_125,D_VOL_PER_HA_125,DW_VOL_PER_HA_125",
			"22262616,23648978,093F031,49482966,1,P,,1,,,,4,,,PLI,95,SX,5,,,,,,,,,,,,,,,,,,,,",
			"22263381,23650108,093F031,50462399,1,P,,1,,,,10,,,SX,65,PLI,35,,,,,,,,,,,,,,,,,,,,",
			"22263381,23650107,093F031,50462399,D,D,,,,,,,2.55,101,PL,85,SX,15,,,,,,,,,80,17,,,,,,,,,,",
			"22263497,23650276,093F031,49512929,1,P,,1,,,,20,,,PLI,95,SX,5,,,,,,,,,,,,,,,,,,,,",
			"22264492,23651760,093F021,58021893,1,P,,1,,,,20,,,PLI,100,,,,,,,,,,,,,,,,,,,,,,",
			"22264492,23651761,093F021,58021893,D,D,,,,,,,8.841709,233,PLI,100,,,,,,,,,,,80,16,,,,,,,,,,",
			"22264784,23652177,093F032,62472327,1,P,,1,,,,1,,,PLI,50,AT,50,,,,,,,,,,,,,,,,,,,,",
			"22264784,23652176,093F032,62472327,D,D,,,,,,,1.466088,42,PLI,100,,,,,,,,,,,100,17,,,,,,,,,,",
			"22271652,23662833,093F031,46252136,1,P,,1,,,,28,,,PLI,100,,,,,,,,,,,,,,,,,,,,,,",
			"22271652,23662832,093F031,46252136,D,D,,,,,,,6.93836,343,PL,100,,,,,,,,,,,80,15,,,,,,,,,,"
	);

	private enum ForcedYear {
		REFERENCE_YEAR {
			@Override
			void addTo(Parameters parameters) {
				parameters.addSelectedExecutionOptionsItem(
						ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES
				);
			}
		},
		CURRENT_YEAR {
			@Override
			void addTo(Parameters parameters) {
				parameters.addSelectedExecutionOptionsItem(
						ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES
				);
			}
		},
		GIVEN_YEAR {
			@Override
			void addTo(Parameters parameters) {
				parameters.yearForcedIntoYieldTable(2030);
			}
		};

		abstract void addTo(Parameters parameters);
	}

	private record ProjectionOutput(List<String> errorMessages, String yieldTable) {

		List<Map<String, String>> rows() throws Exception {
			try (var csv = new CSVReader(new StringReader(yieldTable))) {
				var header = csv.readNext();
				var rows = new ArrayList<Map<String, String>>();
				for (var values : csv.readAll()) {
					assertThat(String.join(",", values), values.length, is(header.length));
					var row = new HashMap<String, String>();
					for (int i = 0; i < header.length; i++) {
						row.put(header[i], values[i].strip());
					}
					rows.add(row);
				}
				return rows;
			}
		}
	}

	private static Parameters unknownAgeParameters() {
		// The VDYP7 values use the 7.5 cm utilization class.
		return new Parameters()
				.addUtilsItem(new UtilizationParameter().speciesName("PL").utilizationClass(UtilizationClassSet._7_5))
				.addUtilsItem(new UtilizationParameter().speciesName("S").utilizationClass(UtilizationClassSet._7_5))
				.ageStart(0).ageEnd(300).ageIncrement(10).outputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES);
	}

	private static ProjectionOutput project(Parameters parameters, String polygons, String layers, int expectedPolygons)
			throws Exception {
		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "unknownAge", parameters, false);
				InputStream polygonStream = new ByteArrayInputStream(polygons.getBytes(StandardCharsets.UTF_8));
				InputStream layerStream = new ByteArrayInputStream(layers.getBytes(StandardCharsets.UTF_8))
		) {
			runner.run(
					Map.of(
							ParameterNames.HCSV_POLYGON_INPUT_DATA, polygonStream, //
							ParameterNames.HCSV_LAYERS_INPUT_DATA, layerStream
					)
			);
			assertThat(runner.getLastRunPolygonsProcessed(), is(expectedPolygons));
			assertThat(runner.getLastRunPolygonsSkipped(), is(0));

			try (
					var errorStream = runner.getErrorStream();
					var yieldStream = runner.getContext().getYieldTables().get(0).getAsStream()
			) {
				var errors = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8).lines()
						.filter(line -> line.contains(" - E ")).toList();
				return new ProjectionOutput(errors, new String(yieldStream.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
	}

	private static void assertYields(
			Map<String, String> row, double dominantHeight, double basalArea, double treesPerHectare,
			double wholeStemVolume
	) {
		assertThat(Double.parseDouble(row.get("PRJ_DOM_HT")), closeTo(dominantHeight, 0.001));
		assertThat(Double.parseDouble(row.get("PRJ_BA")), closeTo(basalArea, 0.001));
		assertThat(Double.parseDouble(row.get("PRJ_TPH")), closeTo(treesPerHectare, 0.01));
		assertThat(Double.parseDouble(row.get("PRJ_VOL_WS")), closeTo(wholeStemVolume, 0.001));
	}

	/**
	 * Layer 1 of these polygons has species but no age, height or site index. When a year is forced into the yield
	 * table, VDYP7 can't determine the age range of the projection and generates no yield tables at all.
	 */
	@ParameterizedTest
	@EnumSource(ForcedYear.class)
	void polygonsOfUnknownAgeHaveNoYieldTablesWhenYearIsForced(ForcedYear forcedYear) throws Exception {
		var parameters = unknownAgeParameters();
		forcedYear.addTo(parameters);

		var output = project(parameters, UNKNOWN_AGE_POLYGONS, UNKNOWN_AGE_LAYERS, 6);

		// The CSV writer writes the header with the first row, so there is no output without rows.
		assertThat(output.yieldTable(), is(""));

		var expectedErrors = new ArrayList<Matcher<? super String>>();
		for (var featureId : List.of("22262616", "22263381", "22263497", "22264492", "22264784", "22271652")) {
			expectedErrors.add(startsWith(featureId + ":1 - E CORELIBRARYERROR"));
			expectedErrors.add(
					startsWith(featureId + " - E INVALIDSITEINFO - unable to determine the age range of the projection")
			);
		}
		assertThat(output.errorMessages(), contains(expectedErrors));
	}

	/**
	 * When no year is forced, VDYP7 generates no rows for layer 1 and a single row for each dead layer. Expected values
	 * are from VDYP7 7.40b.
	 */
	@Test
	void deadLayersHaveYieldTablesWhenPrimaryLayerAgeIsUnknown() throws Exception {
		var output = project(unknownAgeParameters(), UNKNOWN_AGE_POLYGONS, UNKNOWN_AGE_LAYERS, 6);

		assertThat(output.errorMessages(), hasSize(6));
		assertThat(output.errorMessages(), everyItem(containsString(":1 - E CORELIBRARYERROR")));

		var rows = output.rows();
		assertThat(
				rows.stream()
						.map(
								row -> String.join(
										" ", row.get("FEATURE_ID"), row.get("LAYER_ID"), row.get("PROJECTION_YEAR"),
										row.get("PRJ_TOTAL_AGE")
								)
						).toList(),
				contains("22263381 D 2024 80", "22264492 D 2024 80", "22264784 D 2024 100", "22271652 D 2024 80")
		);
		assertYields(rows.get(0), 17.01163, 2.55001, 101.00, 14.9879);
		assertYields(rows.get(1), 15.92888, 8.84172, 233.00, 51.4612);
		assertYields(rows.get(2), 16.99246, 1.46608, 42.00, 9.3004);
		assertYields(rows.get(3), 14.97807, 6.93836, 342.99, 36.5620);
	}

	/**
	 * VDYP7 projects a veteran layer even if the age of the primary layer is unknown. Expected values are from VDYP7
	 * 7.40b.
	 */
	@Test
	void veteranLayerIsProjectedWhenPrimaryLayerAgeIsUnknown() throws Exception {
		var polygons = String.join(
				"\n",
				UNKNOWN_AGE_POLYGONS.lines()
						.filter(line -> line.startsWith("FEATURE_ID") || line.startsWith("22264492")).toList()
		);
		var layers = String.join(
				"\n", //
				UNKNOWN_AGE_LAYERS.lines().findFirst().orElseThrow(), //
				"22264492,23651760,093F021,58021893,1,P,,1,,,,20,,,PLI,100,,,,,,,,,,,,,,,,,,,,,,", //
				"22264492,23651761,093F021,58021893,V,V,,,,,,5,3,20,PLI,100,,,,,,,,,,,150,25,,,,,,,,,,"
		);

		var output = project(unknownAgeParameters(), polygons, layers, 1);

		assertThat(output.errorMessages(), contains(startsWith("22264492:1 - E CORELIBRARYERROR")));

		var rows = output.rows();
		assertThat(
				rows.stream().map(row -> row.get("LAYER_ID") + " " + row.get("PROJECTION_YEAR")).toList(),
				is(IntStream.rangeClosed(0, 30).mapToObj(i -> "V " + (1874 + 10 * i)).toList())
		);
		assertYields(rows.get(0), 25.0, 2.99999, 20.01, 31.8337); // back
		assertYields(rows.get(15), 25.01825, 2.99999, 20.01, 31.8337); // reference year
		assertYields(rows.get(30), 25.01825, 2.99999, 20.01, 31.8337); // forward
	}

	/**
	 * VDYP7 reports a secondary species height only when a layer has at least two site species. PA and PL combine into
	 * one site species, as do C and Y, so PL/PA (12602563) and CW/YC (6123592) layers have no secondary height, while a
	 * PLI/SX layer (13919428) does.
	 */
	@Test
	void secondaryHeightNeedsTwoSiteSpecies() throws Exception {
		var parameters = new Parameters().yearStart(2025).yearEnd(2030)
				.outputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES)
				.addSelectedExecutionOptionsItem(
						ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE
				);

		var polygons = String.join(
				"\n",
				"FEATURE_ID,MAP_ID,POLYGON_NUMBER,ORG_UNIT,TSA_NAME,TFL_NAME,INVENTORY_STANDARD_CODE,TSA_NUMBER,SHRUB_HEIGHT,SHRUB_CROWN_CLOSURE,SHRUB_COVER_PATTERN,HERB_COVER_TYPE_CODE,HERB_COVER_PCT,HERB_COVER_PATTERN_CODE,BRYOID_COVER_PCT,BEC_ZONE_CODE,CFS_ECOZONE,PRE_DISTURBANCE_STOCKABILITY,YIELD_FACTOR,NON_PRODUCTIVE_DESCRIPTOR_CD,BCLCS_LEVEL1_CODE,BCLCS_LEVEL2_CODE,BCLCS_LEVEL3_CODE,BCLCS_LEVEL4_CODE,BCLCS_LEVEL5_CODE,PHOTO_ESTIMATION_BASE_YEAR,REFERENCE_YEAR,PCT_DEAD,NON_VEG_COVER_TYPE_1,NON_VEG_COVER_PCT_1,NON_VEG_COVER_PATTERN_1,NON_VEG_COVER_TYPE_2,NON_VEG_COVER_PCT_2,NON_VEG_COVER_PATTERN_2,NON_VEG_COVER_TYPE_3,NON_VEG_COVER_PCT_3,NON_VEG_COVER_PATTERN_3,LAND_COVER_CLASS_CD_1,LAND_COVER_PCT_1,LAND_COVER_CLASS_CD_2,LAND_COVER_PCT_2,LAND_COVER_CLASS_CD_3,LAND_COVER_PCT_3",
				"6123592,092G046,2013,DCK,UNK,UNK,V,UNK,0.5,55,8,HE,10,3,,CWH,13,77.0,1.000,,V,N,U,SL,OP,1996,1996,,RZ,10,2,E,1,3,,,,SL,90,R,1,,",
				"12602563,092O022,43919759,DCC,UNK,UNK,F,UNK,,,,,,,,ESSF,14,81.0,1.000,,V,T,U,TC,SP,2004,2004,2,,,,,,,,,,,,,,,",
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layers = String.join(
				"\n",
				"FEATURE_ID,TREE_COVER_LAYER_ESTIMATED_ID,MAP_ID,POLYGON_NUMBER,LAYER_LEVEL_CODE,VDYP7_LAYER_CD,LAYER_STOCKABILITY,FOREST_COVER_RANK_CODE,NON_FOREST_DESCRIPTOR_CODE,EST_SITE_INDEX_SPECIES_CD,ESTIMATED_SITE_INDEX,CROWN_CLOSURE,BASAL_AREA_75,STEMS_PER_HA_75,SPECIES_CD_1,SPECIES_PCT_1,SPECIES_CD_2,SPECIES_PCT_2,SPECIES_CD_3,SPECIES_PCT_3,SPECIES_CD_4,SPECIES_PCT_4,SPECIES_CD_5,SPECIES_PCT_5,SPECIES_CD_6,SPECIES_PCT_6,EST_AGE_SPP1,EST_HEIGHT_SPP1,EST_AGE_SPP2,EST_HEIGHT_SPP2,ADJ_IND,LOREY_HEIGHT_75,BASAL_AREA_125,WS_VOL_PER_HA_75,WS_VOL_PER_HA_125,CU_VOL_PER_HA_125,D_VOL_PER_HA_125,DW_VOL_PER_HA_125",
				"6123592,5215142,092G046,2013,1,P,,1,,HW,27.0,2,2.000000,1300,CW,60.00,YC,40.00,,,,,,,,,6,1.00,6,1.00,,,,,,,,",
				"12602563,12394939,092O022,43919759,1,P,,1,,,,25,2.362120,295,PL,52.00,PA,48.00,,,,,,,,,68,7.55,68,7.54,,,,,,,,",
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "scnd-ht", parameters, false);
				InputStream polygonStream = new ByteArrayInputStream(polygons.getBytes(StandardCharsets.UTF_8));
				InputStream layerStream = new ByteArrayInputStream(layers.getBytes(StandardCharsets.UTF_8))
		) {
			runner.run(
					Map.of(
							ParameterNames.HCSV_POLYGON_INPUT_DATA, polygonStream,
							ParameterNames.HCSV_LAYERS_INPUT_DATA, layerStream
					)
			);

			String errors;
			try (var errorStream = runner.getErrorStream()) {
				errors = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
			}

			try (
					var yieldStream = runner.getContext().getYieldTables().get(0).getAsStream();
					var csv = new CSVReader(new InputStreamReader(yieldStream, StandardCharsets.UTF_8))
			) {
				var header = List.of(csv.readNext());
				int featureIdColumn = header.indexOf("FEATURE_ID");
				int layerIdColumn = header.indexOf("LAYER_ID");
				int secondaryHeightColumn = header.indexOf("PRJ_SCND_HT");
				assertTrue(secondaryHeightColumn >= 0, header.toString());

				var primaryRows = csv.readAll().stream().filter(row -> "1".equals(row[layerIdColumn].strip()))
						.collect(Collectors.groupingBy(row -> row[featureIdColumn].strip()));
				assertEquals(Set.of("12602563", "6123592", "13919428"), primaryRows.keySet(), errors);

				for (var featureId : List.of("12602563", "6123592")) {
					assertTrue(
							primaryRows.get(featureId).stream().allMatch(row -> row[secondaryHeightColumn].isBlank()),
							featureId
					);
				}
				assertTrue(
						primaryRows.get("13919428").stream().noneMatch(row -> row[secondaryHeightColumn].isBlank()),
						"13919428"
				);
			}
		}
	}

	@Test
	void lowSiteIndexPolygonsSkipStartModelButStillProduceYieldTables() throws Exception {
		var parameters = new Parameters().ageStart(0).ageEnd(250).ageIncrement(10)
				.outputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_ENABLE_ERROR_LOGGING)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE)
				.addSelectedExecutionOptionsItem(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES);

		try (
				var runner = new ProjectionRunner(ProjectionRequestKind.HCSV, "low-site-index", parameters, false);
				InputStream polygons = getClass().getResourceAsStream("/test-data/low-site-index/polygons.csv");
				InputStream layers = getClass().getResourceAsStream("/test-data/low-site-index/layers.csv")
		) {
			runner.run(
					Map.of(
							ParameterNames.HCSV_POLYGON_INPUT_DATA, polygons, ParameterNames.HCSV_LAYERS_INPUT_DATA,
							layers
					)
			);

			String errors;
			try (var errorStream = runner.getErrorStream()) {
				errors = new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
			}
			assertEquals(4L, errors.lines().filter(line -> line.contains("very low site index")).count(), errors);
			assertFalse(errors.contains("CORELIBRARYERROR"), errors);
			assertEquals(4, runner.getLastRunPolygonsProcessed());
			assertEquals(0, runner.getLastRunPolygonsSkipped());

			try (
					var yieldStream = runner.getContext().getYieldTables().get(0).getAsStream();
					var csv = new CSVReader(new InputStreamReader(yieldStream, StandardCharsets.UTF_8))
			) {
				var header = List.of(csv.readNext());
				int featureIdColumn = header.indexOf("FEATURE_ID");
				int wholeStemVolumeColumn = header.indexOf("PRJ_VOL_WS");
				assertTrue(featureIdColumn >= 0, header.toString());
				assertTrue(wholeStemVolumeColumn >= 0, header.toString());

				var rows = csv.readAll();
				assertEquals(
						Set.of("3643870", "3643914", "3643985", "6429825"),
						rows.stream().map(row -> row[featureIdColumn]).collect(Collectors.toSet()), errors
				);
				// The projection type is disabled, so no volumes are projected.
				assertTrue(rows.stream().allMatch(row -> row[wholeStemVolumeColumn].isBlank()), errors);
			}
		}
	}
}
