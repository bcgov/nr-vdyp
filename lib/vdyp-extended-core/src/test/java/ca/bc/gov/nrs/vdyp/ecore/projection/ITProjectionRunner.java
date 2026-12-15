package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.opencsv.CSVReader;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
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
