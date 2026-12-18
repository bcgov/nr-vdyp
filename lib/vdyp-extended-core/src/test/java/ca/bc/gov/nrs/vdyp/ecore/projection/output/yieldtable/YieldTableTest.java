package ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable;

import static ca.bc.gov.nrs.vdyp.test.TestUtils.LAYER_CSV_HEADER_LINE;
import static ca.bc.gov.nrs.vdyp.test.TestUtils.POLYGON_CSV_HEADER_LINE;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.closeTo;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.recordHasProperty;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.opencsv.exceptions.CsvException;

import ca.bc.gov.nrs.api.helpers.ResultYieldTable;
import ca.bc.gov.nrs.api.helpers.TestHelper;
import ca.bc.gov.nrs.api.helpers.TestProjectionResultsReader;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.AbstractProjectionRequestException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.StandYieldCalculationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.StandYieldMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.UtilizationClassSet;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.UtilizationParameter;
import ca.bc.gov.nrs.vdyp.ecore.projection.PolygonProjectionState;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionStageCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvPolygonStream;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.ModelTestAccess;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonMessage;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Species;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Vdyp7Constants;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.utils.FileHelper;
import ca.bc.gov.nrs.vdyp.io.parse.value.ValueParser;
import ca.bc.gov.nrs.vdyp.model.BecDefinition;
import ca.bc.gov.nrs.vdyp.model.LayerType;
import ca.bc.gov.nrs.vdyp.model.Region;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;
import ca.bc.gov.nrs.vdyp.model.VdypPolygon;
import ca.bc.gov.nrs.vdyp.model.VdypSpecies;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SP0Name;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexAgeType;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.CommonCalculatorException;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.NoAnswerException;
import ca.bc.gov.nrs.vdyp.test.TestUtils;
import ca.bc.gov.nrs.vdyp.test.VdypMatchers;

class YieldTableTest {

	public static final Logger logger = LoggerFactory.getLogger(YieldTableTest.class);

	private static String TEST_PROJECTION_ID = "TestProjectionId";
	private static long TEST_POLYGON_NUMBER = 12345678;

	private static TestHelper testHelper;
	private static Path relativeResourcePath = Path
			.of(FileHelper.TEST_DATA_FILES, FileHelper.YIELD_TABLE_TEST_DATA, "1");

	@BeforeAll
	public static void startUp() {
		testHelper = new TestHelper();
	}

	@Test
	void testSuppliedBasalAreaAndTreesPerHectareAddLayerAndSpeciesMessages()
			throws AbstractProjectionRequestException, IOException {
		var result = generateSubstitutedYields(suppliedYieldSubstitutionParameters(), "10", "300");

		assertThat(result.messages().size(), is(4));
		assertLayerCopyMessage(result, 0, PolygonMessageKind.SPECIES_TOO_SHORT);
		assertLayerCopyMessage(result, 1, PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER);
		assertLayerCopyMessage(result, 2, PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER);
		assertLayerCopyMessage(result, 3, PolygonMessageKind.SPECIES_TOO_SHORT);
	}

	@Test
	void testSuppliedBasalAreaAddsLayerMessage() throws AbstractProjectionRequestException, IOException {
		var result = generateSubstitutedYields(suppliedYieldSubstitutionParameters(), "10", "");

		assertThat(
				result.messages().stream().map(PolygonMessage::getKind).toList(),
				hasItem(PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER)
		);
	}

	@Test
	void testSuppliedTreesPerHectareAddsLayerMessage() throws AbstractProjectionRequestException, IOException {
		var result = generateSubstitutedYields(suppliedYieldSubstitutionParameters(), "", "300");
		assertThat(
				result.messages().stream().map(PolygonMessage::getKind).toList(),
				hasItem(PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER)
		);
	}

	@Test
	void testMissingSuppliedYieldValuesDoNotAddCopyMessages() throws AbstractProjectionRequestException, IOException {
		var result = generateSubstitutedYields(suppliedYieldSubstitutionParameters(), "", "");

		assertThat(result.messages().size(), is(2));
		assertLayerCopyMessage(result, 0, PolygonMessageKind.SPECIES_TOO_SHORT);
		assertLayerCopyMessage(result, 1, PolygonMessageKind.SPECIES_TOO_SHORT);
	}

	@Test
	void testDisabledSuppliedYieldSubstitutionDoesNotAddCopyMessages()
			throws AbstractProjectionRequestException, IOException {
		var parameters = polygonMessageTestParameters().yearStart(2013).yearEnd(2013)
				.addExcludedExecutionOptionsItem(Parameters.ExecutionOption.DO_ALLOW_BA_AND_TPH_VALUE_SUBSTITUTION);
		var result = generateSubstitutedYields(parameters, "10", "300");

		assertThat(result.messages().size(), is(2));
		assertLayerCopyMessage(result, 0, PolygonMessageKind.SPECIES_TOO_SHORT);
		assertLayerCopyMessage(result, 1, PolygonMessageKind.SPECIES_TOO_SHORT);
	}

	private Parameters suppliedYieldSubstitutionParameters() {
		return polygonMessageTestParameters().yearStart(2013).yearEnd(2015).ageIncrement(1)
				.addSelectedExecutionOptionsItem(Parameters.ExecutionOption.DO_ALLOW_BA_AND_TPH_VALUE_SUBSTITUTION);
	}

	private record SuppliedYieldResult(Layer layer, List<PolygonMessage> messages) {
	}

	private SuppliedYieldResult
			generateSubstitutedYields(Parameters parameters, String basalArea, String treesPerHectare)
					throws AbstractProjectionRequestException, IOException {
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		var polygon = polygonForMessageTests(context, basalArea, treesPerHectare);
		var layerInfo = polygon.getReportingInfo().getLayerReportingInfos().values().iterator().next();
		var layer = layerInfo.getLayer();
		// Suppressed per-hectare yields allow supplied values to be substituted at both levels.
		layer.setDoSuppressPerHAYields(true);
		var existingMessages = polygon.getMessages().size();
		try (var yieldTable = YieldTable.of(context)) {
			yieldTable.startGeneration();
			yieldTable.generateYieldTableForPolygonLayer(
					polygon, Map.of(), new PolygonProjectionState(), layerInfo, false
			);
			yieldTable.endGeneration();
		}
		return new SuppliedYieldResult(
				layer, List.copyOf(polygon.getMessages().subList(existingMessages, polygon.getMessages().size()))
		);
	}

	private void assertLayerCopyMessage(SuppliedYieldResult result, int index, PolygonMessageKind kind) {
		assertCopyMessage(result, index, kind);
		assertThat(result.messages().get(index).getStand(), Matchers.nullValue());
	}

	private void assertCopyMessage(SuppliedYieldResult result, int index, PolygonMessageKind kind) {
		var message = result.messages().get(index);
		assertThat(message.getKind(), is(kind));
		assertThat(message.getPolygon(), is(result.layer().getPolygon()));
		assertThat(message.getLayer(), is(result.layer()));
	}

	@Test
	void testShortSpeciesDataAddsCheckedPolygonMessage() throws AbstractProjectionRequestException, IOException {
		var parameters = polygonMessageTestParameters().yearStart(2013).yearEnd(2014).ageIncrement(1);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		var polygon = polygonForMessageTests(context, "10", "300");
		var layerInfo = polygon.getReportingInfo().getLayerReportingInfos().values().iterator().next();
		var state = new PolygonProjectionState();
		state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
		state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());
		var yieldTable = YieldTable.of(context);
		try (yieldTable) {
			yieldTable.startGeneration();
			yieldTable.generateYieldTableForPolygonLayer(polygon, Map.of(), state, layerInfo, false);
			yieldTable.endGeneration();
		}
		assertThat(new String(yieldTable.getAsStream().readAllBytes()), containsString("2014"));
		var shortSpeciesMessages = polygon.getMessages().stream()
				.filter(m -> m.getKind() == PolygonMessageKind.SPECIES_TOO_SHORT).toList();
		assertThat(shortSpeciesMessages.size(), is(2));
		var shortSpeciesMessage = shortSpeciesMessages.get(0);
		assertThat(shortSpeciesMessage.getLayer(), is(layerInfo.getLayer()));
		assertThat(shortSpeciesMessage.getSeverity(), is(MessageSeverityCode.INFORMATION));
		assertThat(shortSpeciesMessage.getReturnCode(), is(ReturnCode.ERROR_INVALIDSITEINFO));
		assertThat(
				shortSpeciesMessage.getReportMessageText(),
				containsString("at stand age \"180\" is too short to generate yields for species \"PL\"")
		);
		assertTrue(layerInfo.getLayer().isAgeRequestedWithoutYields());
		assertThat(layerInfo.getLayer().getFirstAgeWithYields(), is(0));
	}

	private Parameters polygonMessageTestParameters() {
		return testHelper.addSelectedOptions(
				new Parameters(), Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES,
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER,
				Parameters.ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE,
				Parameters.ExecutionOption.DO_INCLUDE_AGE_ROWS_IN_YIELD_TABLE,
				Parameters.ExecutionOption.DO_INCLUDE_YEAR_ROWS_IN_YIELD_TABLE
		);
	}

	private Polygon polygonForMessageTests(ProjectionContext context, String basalArea, String treesPerHectare)
			throws AbstractProjectionRequestException, IOException {
		var polygonInput = TestUtils.makeInputStream(
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layerInput = TestUtils.makeInputStream(
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20," + basalArea + "," + treesPerHectare
						+ ",PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);
		return new HcsvPolygonStream(context, polygonInput, layerInput).getNextPolygon();
	}

	@Test
	void testDetermineSpeciesProjectionFactorWithoutDuplicates() {

		var polygon = new Polygon.Builder().build();
		var layer = new Layer.Builder().polygon(polygon).layerId("1").build();
		var stand = new Stand.Builder().sp0Code("P").layer(layer).build();

		var sp0 = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(0.0).build();
		stand.addSpeciesGroup(sp0, 0);

		var unit = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(60.0).build();
		var other = new Species.Builder().stand(stand).speciesCode("SX").speciesPercent(40.0).build();
		stand.addSp64(unit);
		stand.addSp64(other);

		assertThat(YieldTable.determineSpeciesProjectionFactor(unit, 0), closeTo(0.6, 0.00001));
	}

	@Test
	void testDetermineSpeciesProjectionFactorWithDuplicatesUsesOccurrenceOrder() {

		var polygon = new Polygon.Builder().build();
		var layer = new Layer.Builder().polygon(polygon).layerId("1").build();
		var stand = new Stand.Builder().sp0Code("P").layer(layer).build();

		var sp0 = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(0.0).build();
		stand.addSpeciesGroup(sp0, 0);

		var unit = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(60.0).build();
		stand.addSp64(unit);

		var duplicate = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(40.0).build();
		unit.addDuplicate(duplicate);
		stand.getSpeciesGroup().addDuplicate(duplicate);

		assertThat(YieldTable.determineSpeciesProjectionFactor(unit, 0), closeTo(0.6, 0.00001));
		assertThat(YieldTable.determineSpeciesProjectionFactor(unit, 1), closeTo(0.4, 0.00001));
		assertThat(YieldTable.determineSpeciesProjectionFactor(unit, 2), closeTo(0.6, 0.00001));
	}

	@Test
	void testToYieldTableGenerationExceptionIncludesFeatureId() throws AbstractProjectionRequestException {

		var parameters = new Parameters().ageStart(0).ageEnd(100);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		var polygon = new Polygon.Builder().featureId(13919428).referenceYear(2013).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);

		var ex = AbstractCSVTypeYieldTableWriter.toYieldTableGenerationException(rowContext, new CsvException("boom"));

		assertThat(ex.getMessage(), is("Polygon 13919428: boom"));
	}

	@Test
	void testStandYieldCalculationExceptionIncludesLayerForLayerTable() throws AbstractProjectionRequestException {

		var parameters = new Parameters().ageStart(0).ageEnd(100);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		var polygon = new Polygon.Builder().featureId(13919428).referenceYear(2013).build();
		var layer = new Layer.Builder().polygon(polygon).layerId("1").build();
		var layerReportingInfo = new LayerReportingInfo.Builder().layer(layer).sourceLayerID(0).build();
		layerReportingInfo.setSpeciesReportingInfos(new ArrayList<>());
		var state = new PolygonProjectionState();

		var layerRowContext = YieldTableRowContext.of(context, polygon, state, layerReportingInfo);
		var polygonRowContext = YieldTableRowContext.of(context, polygon, state, null);

		var templateEx = YieldTable
				.standYieldCalculationException(layerRowContext, StandYieldMessageKind.YEAR_OUT_OF_RANGE, 5);
		assertThat(templateEx.getMessage(), containsString("Polygon 13919428 Layer 1"));

		var causeEx = YieldTable.standYieldCalculationException(layerRowContext, new IllegalStateException("boom"));
		assertThat(causeEx.getMessage(), containsString("Polygon 13919428 Layer 1"));

		var templateExPolygon = YieldTable
				.standYieldCalculationException(polygonRowContext, StandYieldMessageKind.YEAR_OUT_OF_RANGE, 5);
		assertThat(templateExPolygon.getMessage(), is("Polygon 13919428: calendar year must be at least zero"));

		var causeExPolygon = YieldTable
				.standYieldCalculationException(polygonRowContext, new IllegalStateException("boom"));
		assertThat(causeExPolygon.getMessage(), containsString("Polygon 13919428"));
	}

	@Test
	void testGenerateYieldTableFramework() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //

				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //

				Parameters.ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES, //
				Parameters.ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES
		);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var yieldTable = YieldTable.of(context);

		yieldTable.startGeneration();
		yieldTable.endGeneration();

		var content = new String(yieldTable.getAsStream().readAllBytes());
		assertTrue(content.length() == 0);
	}

	static Stream<Arguments> yieldTableWriterTypes() {
		return Stream.of(
				Arguments.of(Parameters.OutputFormat.DCSV, ProjectionRequestKind.DCSV), //
				Arguments.of(Parameters.OutputFormat.PLOTSY, ProjectionRequestKind.HCSV), //
				Arguments.of(Parameters.OutputFormat.YIELD_TABLE, ProjectionRequestKind.HCSV)
		);
	}

	@ParameterizedTest
	@MethodSource("yieldTableWriterTypes")
	void testGenerateYieldTableFramework(Parameters.OutputFormat format, ProjectionRequestKind kind)
			throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters().outputFormat(format), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //

				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //

				Parameters.ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES
		);

		if (format != Parameters.OutputFormat.DCSV) {
			parameters.ageStart(0).ageEnd(100);
		}

		var context = new ProjectionContext(kind, TEST_PROJECTION_ID, parameters, false);

		var yieldTable = YieldTable.of(context);

		yieldTable.startGeneration();
		yieldTable.endGeneration();

		var content = new String(yieldTable.getAsStream().readAllBytes());
		if (format == Parameters.OutputFormat.YIELD_TABLE) {
			assertFalse(content.isEmpty()); // this should have only the text headers
		} else {
			assertTrue(content.isEmpty());
		}
	}

	@Test
	void testNoLayerReportingInfo() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var yieldTable = YieldTable.of(context);

		assertThrows(
				IllegalArgumentException.class,
				() -> yieldTable
						.generateYieldTableForPolygonLayer(new Polygon.Builder().build(), null, null, null, true)
		);

	}

	@Test
	void testMinimalYieldTableGeneration() throws AbstractProjectionRequestException, IOException {

		var parameters = new Parameters();

		// Either an age range or a year range must be supplied.
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		var polygon = new Polygon.Builder().polygonNumber(TEST_POLYGON_NUMBER).build();

		var yieldTable = YieldTable.of(context);

		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();

			ProjectionResultsReader forwardReader = new NullProjectionResultsReader();
			ProjectionResultsReader backReader = new NullProjectionResultsReader();
			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			yieldTable.generateYieldTableForPolygon(polygon, projectionResults, state, false);

		} finally {
			yieldTable.endGeneration();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());
		assertTrue(content.length() == 0);
	}

	@Test
	void testSinglePolygonYieldTableGeneration() throws AbstractProjectionRequestException, IOException {

		var parameters = new Parameters();
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			yieldTable.generateYieldTableForPolygon(
					polygon, projectionResults, state, false /* don't generate detailed table header */
			);
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var resultYieldTable = new ResultYieldTable(new String(yieldTable.getAsStream().readAllBytes()));
		assertTrue(resultYieldTable.containsKey("13919428"));
		assertTrue(resultYieldTable.get("13919428").containsKey(""));
	}

	@Test
	void testIncludeSmall() throws AbstractProjectionRequestException, IOException {

		var parameters = new Parameters();
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);

		// Include small utilization class
		parameters
				.addUtilsItem(new UtilizationParameter().speciesName("PL").utilizationClass(UtilizationClassSet._4_0));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			yieldTable.generateYieldTableForPolygon(
					polygon, projectionResults, state, false /* don't generate detailed table header */
			);
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var resultYieldTable = new ResultYieldTable(new String(yieldTable.getAsStream().readAllBytes()));
		assertThat(
				resultYieldTable,
				VdypMatchers.recursiveHasEntry(is("13919428"), is(""), is("2029"), is("PRJ_LOREY_HT"))
						.withValue(VdypMatchers.parseAs(closeTo(15.57318f), ValueParser.FLOAT))
		);

	}

	@Test
	void testDoIncludeSecondarySpeciesDominantHeight() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters().yearStart(2025).yearEnd(2030), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //

				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //

				Parameters.ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES, //
				Parameters.ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES, //
				Parameters.ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE
		);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, false
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var resultYieldTable = new ResultYieldTable(new String(yieldTable.getAsStream().readAllBytes()));
		assertTrue(resultYieldTable.containsKey("13919428"));
		assertTrue(resultYieldTable.get("13919428").containsKey("1"));

		var yieldTableRow = resultYieldTable.get("13919428").get("1").get("2025");
		assertTrue(yieldTableRow.containsKey("PRJ_SCND_HT"));
	}

	static Stream<Arguments> projectedLayerSiteIndexes() {
		return Stream.of(Arguments.of(null, 18.2), Arguments.of(24.5, 24.5));
	}

	@ParameterizedTest
	@MethodSource("projectedLayerSiteIndexes")
	void testProjectedLayerSiteIndexFallsBackToFirstSpeciesAsSupplied(Double leadingSiteIndex, double expectedSiteIndex)
			throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters().yearStart(2025).yearEnd(2025),
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES,
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER,
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE
		);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,40.00,SX,35.00,SW,25.00,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					// SX and SW combine into the leading group; PL remains first as supplied.
					var firstSupplied = layer.getSp0sAsSupplied().get(0);
					var leading = layer.getSp0sByPercent().get(0);
					assertThat(firstSupplied.getSpeciesGroup().getSpeciesCode(), is("PL"));
					assertThat(leading.getSpeciesGroup().getSpeciesCode(), is("S"));
					firstSupplied.getSpeciesGroup().setSiteIndex(18.2);
					leading.getSpeciesGroup().setSiteIndex(leadingSiteIndex);

					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, false
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var resultYieldTable = new ResultYieldTable(new String(yieldTable.getAsStream().readAllBytes()));
		assertTrue(resultYieldTable.containsKey("13919428"));
		assertTrue(resultYieldTable.get("13919428").containsKey("1"));

		var yieldTableRow = resultYieldTable.get("13919428").get("1").get("2025");
		assertThat(
				yieldTableRow.get("PRJ_SITE_INDEX"),
				VdypMatchers.parseAs(closeTo(expectedSiteIndex), ValueParser.DOUBLE)
		);
	}

	@Test
	void testMOFVolumes() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters().yearStart(2025).yearEnd(2030),
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES,
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_BIOMASS,
				Parameters.ExecutionOption.DO_INCLUDE_SPECIES_PROJECTION
		);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,100,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, false
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var resultYieldTable = new ResultYieldTable(new String(yieldTable.getAsStream().readAllBytes()));
		assertTrue(resultYieldTable.containsKey("13919428"));
		assertTrue(resultYieldTable.get("13919428").containsKey("1"));
	}

	@Test
	void testGetDoSuppressPerHAYields() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON, //
				Parameters.ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE

		);
		testHelper.addExcludedOptions(parameters, Parameters.ExecutionOption.DO_ALLOW_BA_AND_TPH_VALUE_SUBSTITUTION);
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		// "NSR" in NON_PRODUCTIVE_DESCRIPTOR_CD field turns on SuppressPerHAYields
		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,NSR,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			resourceFolderPath = vdypPolygonStreamFile.getParent().toAbsolutePath();

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			yieldTable.generateYieldTableForPolygon(
					polygon, projectionResults, state, false /* don't generate detailed table header */
			);
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var csvContent = yieldTable.getAsStream().readAllBytes();
		var csvFilePath = Path.of(resourceFolderPath.toString(), "outputYieldTable.csv");
		Files.write(csvFilePath, csvContent);
		logger.info("Resulting CSV file written to " + csvFilePath);

		var stringContent = new String(csvContent);
		var vdyp8ResultYieldTable = new ResultYieldTable(stringContent);

		var string7Content = Files
				.readString(Path.of(resourceFolderPath.toString(), "vdyp7_Output_YldTbl-do-suppress.csv"));
		var vdyp7ResultYieldTable = new ResultYieldTable(string7Content);

		ResultYieldTable.compareWithTolerance(vdyp7ResultYieldTable, vdyp8ResultYieldTable, 0.01, "PRJ_MODE"::equals);
	}

	@Test
	void testTextYieldTableWriter() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON
		);
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);
		parameters.setOutputFormat(Parameters.OutputFormat.YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		// "NSR" in NON_PRODUCTIVE_DESCRIPTOR_CD field turns on SuppressPerHAYields
		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			resourceFolderPath = vdypPolygonStreamFile.getParent().toAbsolutePath();

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			yieldTable.generateYieldTableForPolygon(polygon, projectionResults, state, true);
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		assertThat(content.length(), greaterThan(0));
	}

	@Test
	void testTextYieldTableWriterForLayer() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON
		);
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);
		parameters.setOutputFormat(Parameters.OutputFormat.YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		// "NSR" in NON_PRODUCTIVE_DESCRIPTOR_CD field turns on SuppressPerHAYields
		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		assertThat(content.length(), greaterThan(0));
	}

	@Test
	void testCSVCFSBiomassTable() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON
		);
		testHelper.addExcludedOptions(parameters, Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES);
		parameters.setYearStart(2013);
		parameters.setYearEnd(2050);
		parameters.setOutputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		// "NSR" in NON_PRODUCTIVE_DESCRIPTOR_CD field turns on SuppressPerHAYields
		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateCfsBiomassTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());
		ResultYieldTable csvTable = new ResultYieldTable(content);
		var yieldTableRow = csvTable.get("13919428").get("1").get("2013");
		/* DO_INCLUDE_PROJECTION_MODE_IN_YIELD_TABLE - default on */
		assertTrue(yieldTableRow.containsKey("PRJ_MODE"));
		assertTrue(yieldTableRow.containsKey("POLYGON_ID"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_STEM"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_BARK"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_BRANCH"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_FOLIAGE"));
		assertFalse(yieldTableRow.containsKey("PRJ_VOL_WS"));
	}

	@Test
	void testCSVBothVolumeAndCFSBiomassTable() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES,
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS,
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE,
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER,
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON
		);
		parameters.setYearStart(2013);
		parameters.setYearEnd(2050);
		parameters.setOutputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat"));
			var vdypSpeciesStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat"));
			var vdypUtilizationsStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat"));

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());
		ResultYieldTable csvTable = new ResultYieldTable(content);
		var yieldTableRow = csvTable.get("13919428").get("1").get("2013");

		assertTrue(yieldTableRow.containsKey("PRJ_VOL_WS"));
		assertTrue(yieldTableRow.containsKey("PRJ_VOL_CU"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_STEM"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_BARK"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_BRANCH"));
		assertTrue(yieldTableRow.containsKey("PRJ_CFS_BIO_FOLIAGE"));
	}

	@Test
	void testTextCFSBiomassTable() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON, //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES
		);
		parameters.setYearStart(2013);
		parameters.setYearEnd(2050);
		parameters.setOutputFormat(Parameters.OutputFormat.YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		// "NSR" in NON_PRODUCTIVE_DESCRIPTOR_CD field turns on SuppressPerHAYields
		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
					yieldTable.generateCfsBiomassTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		assertThat(content.length(), greaterThan(0));
		assertThat(content, containsString("Vws"));
		assertThat(content, containsString("Vcu"));
		assertThat(content, containsString("Vdw"));
		assertThat(content, containsString("Vd"));
		assertThat(content, containsString("Vd"));
		assertThat(content, containsString("Bstem"));
		assertThat(content, containsString("Bbark"));
		assertThat(content, containsString("Bbranch"));
		assertThat(content, containsString("Bfol"));
		assertThat(content, containsString("Mode"));
		assertThat(content, containsString("Table Number: 2"));
	}

	static Stream<Arguments> yieldTableExecutionOptions() {
		return Stream.of(
				Arguments.of(
						List.of(
								Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
								Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
								Parameters.ExecutionOption.REPORT_INCLUDE_WHOLE_STEM_VOLUME, //
								Parameters.ExecutionOption.REPORT_INCLUDE_CLOSE_UTILIZATION_VOLUME, //
								Parameters.ExecutionOption.REPORT_INCLUDE_NET_DECAY_VOLUME, //
								Parameters.ExecutionOption.REPORT_INCLUDE_ND_WASTE_VOLUME, //
								Parameters.ExecutionOption.REPORT_INCLUDE_ND_WAST_BRKG_VOLUME, //
								Parameters.ExecutionOption.REPORT_INCLUDE_CULMINATION_VALUES, //
								Parameters.ExecutionOption.REPORT_INCLUDE_VOLUME_MAI,
								Parameters.ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE,
								Parameters.ExecutionOption.DO_INCLUDE_SPECIES_PROJECTION
						),
						"My Testing VDYP Yield Table Report that is longer than 80 characters so that it will be wrapped in the output"
				),
				Arguments.of(
						List.of(
								Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS, //
								Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER
						), //
						"My Testing VDYP Yield Table Report"
				)
		);
	}

	@ParameterizedTest
	@MethodSource("yieldTableExecutionOptions")
	void testMOFFullReportYieldTable(List<Parameters.ExecutionOption> options, String reportTitle)
			throws AbstractProjectionRequestException, IOException {

		var parameters = new Parameters();
		for (var option : options) {
			parameters.addSelectedExecutionOptionsItem(option);
		}

		parameters.setAgeStart(180);
		parameters.setAgeEnd(217);
		parameters.setReportTitle(
				"My Testing VDYP Yield Table Report that is longer than 80 characters so that it will be wrapped in the output"
		);
		parameters.setOutputFormat(Parameters.OutputFormat.TEXT_REPORT);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		Path resourceFolderPath;
		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateCfsBiomassTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		assertThat(content.length(), greaterThan(0));
		assertThat(content, containsString("VDYP Yield Table"));
		assertThat(content, containsString("My Testing VDYP Yield Table Report"));
		assertThat(content, containsString("TABLE PROPERTIES..."));
		assertThat(content, containsString("Species Parameters..."));
		assertThat(content, containsString("Site Index Curves Used..."));
		assertThat(content, containsString("Additional Stand Attributes:"));
		if (options.contains(Parameters.ExecutionOption.DO_INCLUDE_SPECIES_PROJECTION)) {
			assertThat(
					content,
					containsString("WARN: By Species values are only visible in the CSV version of the Yield Table")
			);
		} else {
			assertThat(
					content,
					not(
							containsString(
									"WARN: By Species values are only visible in the CSV version of the Yield Table"
							)
					)
			);
		}
	}

	@Test
	void testTextReportBothVolumeAndCFSBiomassTable() throws AbstractProjectionRequestException, IOException {

		var parameters = testHelper.addSelectedOptions(
				new Parameters(), Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES,
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS,
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER,
				Parameters.ExecutionOption.REPORT_INCLUDE_WHOLE_STEM_VOLUME,
				Parameters.ExecutionOption.REPORT_INCLUDE_CLOSE_UTILIZATION_VOLUME,
				Parameters.ExecutionOption.REPORT_INCLUDE_NET_DECAY_VOLUME,
				Parameters.ExecutionOption.REPORT_INCLUDE_ND_WASTE_VOLUME,
				Parameters.ExecutionOption.REPORT_INCLUDE_ND_WAST_BRKG_VOLUME
		);
		parameters.setAgeStart(180);
		parameters.setAgeEnd(217);
		parameters.setOutputFormat(Parameters.OutputFormat.TEXT_REPORT);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat"));
			var vdypSpeciesStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat"));
			var vdypUtilizationsStream = Files
					.newInputStream(testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat"));

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);
			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, true
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		long reportTitleCount = content.lines().filter(line -> line.contains("VDYP Yield Table")).count();
		assertThat(reportTitleCount, is(1L));

		assertThat(content, containsString("Whole"));
		assertThat(content, containsString("Utilization"));
		assertThat(content, containsString("Decay"));
		assertThat(content, containsString("VOLUME"));
		assertThat(content, containsString("CFS Biomass"));
		assertThat(content, containsString("Stem"));
		assertThat(content, containsString("Bark"));
		assertThat(content, containsString("Branch"));
		assertThat(content, containsString("Foliage"));
		assertThat(content, containsString("(tons/ha)"));
		assertThat(content, containsString("Projected Values......... Both"));

		String dataRow = content.lines().filter(line -> line.startsWith("180 ")).findFirst().orElseThrow();
		assertThat(dataRow, containsString("|"));
		String[] volumeAndBiomassCells = dataRow.split("\\|");
		assertThat(volumeAndBiomassCells.length, greaterThan(5));
	}

	@Test
	void testGetYieldsNullsp0() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(getUtilizationClassLookup());
		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);

		var ex = assertThrows(StandYieldCalculationException.class, () -> yieldTable.getYields(rowContext, 2020, null));
		assertThat(ex.getMessage(), containsString("Polygon 13919428"));
	}

	private Map<SP0Name, UtilizationClassSet> getUtilizationClassLookup() {
		return Map.ofEntries(
				Map.entry(SP0Name.B, UtilizationClassSet._7_5), Map.entry(SP0Name.AC, UtilizationClassSet._7_5),
				Map.entry(SP0Name.AT, UtilizationClassSet._7_5), Map.entry(SP0Name.C, UtilizationClassSet._7_5),
				Map.entry(SP0Name.D, UtilizationClassSet._7_5), Map.entry(SP0Name.E, UtilizationClassSet._7_5),
				Map.entry(SP0Name.F, UtilizationClassSet._7_5), Map.entry(SP0Name.H, UtilizationClassSet._7_5),
				Map.entry(SP0Name.L, UtilizationClassSet._7_5), Map.entry(SP0Name.MB, UtilizationClassSet._7_5),
				Map.entry(SP0Name.Y, UtilizationClassSet._7_5), Map.entry(SP0Name.PA, UtilizationClassSet._7_5),
				Map.entry(SP0Name.PL, UtilizationClassSet._7_5), Map.entry(SP0Name.PW, UtilizationClassSet._7_5),
				Map.entry(SP0Name.PY, UtilizationClassSet._7_5), Map.entry(SP0Name.S, UtilizationClassSet._7_5)
		);
	}

	private Map<SP0Name, UtilizationClassSet> get125UcPLLookup() {
		return Map.ofEntries(Map.entry(SP0Name.PL, UtilizationClassSet._12_5));
	}

	@Test
	void testGetYieldsNullEntity() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(getUtilizationClassLookup());

		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);
		VdypSpecies species = new VdypSpecies.Builder().genus("PL", 1).polygonIdentifier("12345689", 2020)
				.layerType(LayerType.PRIMARY).build();

		var ex = assertThrows(
				StandYieldCalculationException.class, () -> yieldTable.getYields(rowContext, 2020, species, null)
		);
		assertThat(ex.getMessage(), containsString("Polygon 13919428"));
	}

	@Test
	void testGetYieldsSpeciesUC75() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(getUtilizationClassLookup());

		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);

		VdypSpecies species = VdypSpecies.build(sb -> {
			sb.genus("PL", 1);
			sb.polygonIdentifier("12345689", 2020);
			sb.layerType(LayerType.PRIMARY);

			sb.percentGenus(100f);

			sb.loreyHeight(7.7875f, 18.0594f);

			sb.baseArea(0.021361446f, /* 14.962049f, */ 2.1693978f, 3.157458f, 3.080265f, 6.554928f);
			sb.quadMeanDiameter(5.902309f, 17.314062f, 10.060733f, 15.029455f, 20.035698f, 30.987747f);
			sb.treesPerHectare(7.807229f, /* 635.482f, */ 272.89157f, 177.9759f, 97.69879f, 86.915665f);

			sb.wholeStemVolume(0.07903615f, /* 99.580246f, */ 9.413856f, 18.730844f, 21.876747f, 49.558796f);
			sb.closeUtilizationVolumeByUtilization(
					0.0f, /* 77.24904f, */ 0.06674699f, 12.073013f, 18.811207f, 46.298073f
			);
			sb.closeUtilizationVolumeNetOfDecayByUtilization(
					0.0f, /* 76.662056f, */ 0.066385545f, 12.01494f, 18.71253f, 45.868195f
			);
			sb.closeUtilizationVolumeNetOfDecayAndWasteByUtilization(
					0.0f, /* 76.4747f, */ 0.06626506f, 12.000121f, 18.680603f, 45.727592f
			);
			sb.closeUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization(
					0.0f, /* 74.87422f, */ 0.06493976f, 11.758675f, 18.304459f, 44.746147f
			);
		});

		var result = yieldTable.getYields(rowContext, 2020, species);
		assertThat(result, recordHasProperty("basalArea75cm", Matchers.closeTo(14.9620, 0.014)));
		assertThat(result, recordHasProperty("basalArea125cm", Matchers.closeTo(12.7926, 0.012)));
		assertThat(result, recordHasProperty("basalArea", Matchers.closeTo(14.9620, 0.014)));
		assertThat(result, recordHasProperty("diameter", Matchers.closeTo(17.3141, 0.017)));
	}

	@Test
	void testGetYieldsSpeciesUC125() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(get125UcPLLookup());

		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);

		VdypSpecies species = VdypSpecies.build(sb -> {
			sb.genus("PL", 1);
			sb.polygonIdentifier("12345689", 2020);
			sb.layerType(LayerType.PRIMARY);

			sb.percentGenus(100f);

			sb.loreyHeight(7.7875f, 18.0594f);

			sb.baseArea(0.021361446f, /* 14.962049f, */ 2.1693978f, 3.157458f, 3.080265f, 6.554928f);
			sb.quadMeanDiameter(5.902309f, 17.314062f, 10.060733f, 15.029455f, 20.035698f, 30.987747f);
			sb.treesPerHectare(7.807229f, /* 635.482f, */ 272.89157f, 177.9759f, 97.69879f, 86.915665f);

			sb.wholeStemVolume(0.07903615f, /* 99.580246f, */ 9.413856f, 18.730844f, 21.876747f, 49.558796f);
			sb.closeUtilizationVolumeByUtilization(
					0.0f, /* 77.24904f, */ 0.06674699f, 12.073013f, 18.811207f, 46.298073f
			);
			sb.closeUtilizationVolumeNetOfDecayByUtilization(
					0.0f, /* 76.662056f, */ 0.066385545f, 12.01494f, 18.71253f, 45.868195f
			);
			sb.closeUtilizationVolumeNetOfDecayAndWasteByUtilization(
					0.0f, /* 76.4747f, */ 0.06626506f, 12.000121f, 18.680603f, 45.727592f
			);
			sb.closeUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization(
					0.0f, /* 74.87422f, */ 0.06493976f, 11.758675f, 18.304459f, 44.746147f
			);
		});

		var result = yieldTable.getYields(rowContext, 2020, species);
		assertThat(result, recordHasProperty("basalArea75cm", Matchers.closeTo(14.9620, 0.014)));
		assertThat(result, recordHasProperty("basalArea125cm", Matchers.closeTo(12.7926, 0.012)));
		assertThat(result, recordHasProperty("basalArea", Matchers.closeTo(12.7926, 0.012)));
		assertThat(result, recordHasProperty("diameter", Matchers.closeTo(21.1947, 0.021)));
	}

	@Test
	void testGetYieldsLayerSumsEachSpeciesAtItsReportingLevel() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams()
				.setUtils(Map.of(SP0Name.PL, UtilizationClassSet._7_5, SP0Name.S, UtilizationClassSet._12_5));

		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);

		var layer = VdypLayer.build(lb -> {
			lb.polygonIdentifier("12345689", 2020);
			lb.layerType(LayerType.PRIMARY);
			lb.loreyHeightByUtilization(4.0f, 25.0f);
			lb.baseAreaByUtilization(0.0f, 11.0f, 22.0f, 33.0f, 44.0f);

			lb.addSpecies(sb -> {
				sb.genus("PL", 1);
				sb.percentGenus(60.0f);
				sb.isPrimary(true);
				sb.addSite(site -> {
					site.ageTotal(80.0f);
					site.height(30.0f);
					site.siteIndex(25.0f);
					site.siteCurveNumber(42);
				});
				sb.loreyHeight(3.0f, 20.0f);
				sb.baseArea(0.0f, 1.0f, 2.0f, 3.0f, 4.0f);
				sb.treesPerHectare(0.0f, 10.0f, 20.0f, 30.0f, 40.0f);
				sb.wholeStemVolume(0.0f, 1.0f, 2.0f, 3.0f, 4.0f);
				sb.closeUtilizationVolumeByUtilization(0.0f, 2.0f, 4.0f, 6.0f, 8.0f);
				sb.closeUtilizationVolumeNetOfDecayByUtilization(0.0f, 3.0f, 6.0f, 9.0f, 12.0f);
				sb.closeUtilizationVolumeNetOfDecayAndWasteByUtilization(0.0f, 4.0f, 8.0f, 12.0f, 16.0f);
				sb.closeUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization(0.0f, 5.0f, 10.0f, 15.0f, 20.0f);
			});

			lb.addSpecies(sb -> {
				sb.genus("S", 2);
				sb.percentGenus(40.0f);
				sb.baseArea(0.0f, 10.0f, 20.0f, 30.0f, 40.0f);
				sb.treesPerHectare(0.0f, 100.0f, 200.0f, 300.0f, 400.0f);
				sb.wholeStemVolume(0.0f, 10.0f, 20.0f, 30.0f, 40.0f);
				sb.closeUtilizationVolumeByUtilization(0.0f, 20.0f, 40.0f, 60.0f, 80.0f);
				sb.closeUtilizationVolumeNetOfDecayByUtilization(0.0f, 30.0f, 60.0f, 90.0f, 120.0f);
				sb.closeUtilizationVolumeNetOfDecayAndWasteByUtilization(0.0f, 40.0f, 80.0f, 120.0f, 160.0f);
				sb.closeUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization(0.0f, 50.0f, 100.0f, 150.0f, 200.0f);
			});
		});

		var result = yieldTable.getYields(rowContext, 2030, layer.getSpeciesBySp0("PL"), layer);

		assertTrue(result.bYieldsPredicted());
		assertTrue(result.isDominantSp0());
		assertThat(result.sp0Name(), is("PL"));
		assertThat(result.standYear(), is(2030));
		assertThat(result.speciesAge(), is(80.0));
		assertThat(result.dominantHeight(), is(30.0));
		assertThat(result.loreyHeight(), is(25.0));
		assertThat(result.siteIndex(), is(25.0));
		assertThat(result.diameter(), closeTo(35.6825, 0.0001));
		assertThat(result.treesPerHectare(), is(1_000.0));
		assertThat(result.wholeStemVolume(), is(100.0));
		assertThat(result.closeUtilizationVolume(), is(200.0));
		assertThat(result.cuVolumeLessDecay(), is(300.0));
		assertThat(result.cuVolumeLessDecayWastage(), is(400.0));
		assertThat(result.cuVolumeLessDecayWastageBreakage(), is(500.0));
		assertThat(result.basalArea(), is(100.0));
		assertThat(result.basalArea75cm(), is(110.0));
		assertThat(result.basalArea125cm(), is(99.0));
		assertThat(result.reportedStandPercent(), is(60.0));
		assertThat(result.siteIndexCurve(), is(42));
	}

	@Test
	void testGetYieldsSpeciesUsesDefaultsWhenSiteAndYieldDataAreMissing() throws AbstractProjectionRequestException {
		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(Map.of(SP0Name.PL, UtilizationClassSet._7_5));

		var yieldTable = YieldTable.of(context);
		var polygon = new Polygon.Builder().featureId(13919428).build();
		var rowContext = YieldTableRowContext.of(context, polygon, new PolygonProjectionState(), null);
		var species = VdypSpecies.build(sb -> {
			sb.genus("PL", 1);
			sb.polygonIdentifier("12345689", 2020);
			sb.layerType(LayerType.PRIMARY);
			sb.percentGenus(25.0f);
			sb.addSite(site -> {
				// An explicitly present site can still have no projected site values.
			});
		});

		var result = yieldTable.getYields(rowContext, 2040, species);

		assertTrue(result.bYieldsPredicted());
		assertFalse(result.isDominantSp0());
		assertThat(result.sp0Name(), is("PL"));
		assertThat(result.standYear(), is(2040));
		assertThat(result.speciesAge(), is(-9.0));
		assertThat(result.dominantHeight(), is(-9.0));
		assertThat(result.siteIndex(), is(-9.0));
		assertThat(result.diameter(), is(-9.0));
		assertThat(result.treesPerHectare(), is(0.0));
		assertThat(result.basalArea(), is(0.0));
		assertThat(result.reportedStandPercent(), is(25.0));
		assertThat(result.siteIndexCurve(), is(-9));
	}

	@Test
	void testCSVYieldTableFileUploadMode_IncludesMetadataColumns()
			throws AbstractProjectionRequestException, IOException {

		// File Upload mode: DO_ENABLE_PROJECTION_REPORT is NOT included
		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_INCLUDE_POLYGON_RECORD_ID_IN_YIELD_TABLE, //
				Parameters.ExecutionOption.DO_INCLUDE_FILE_HEADER
		);
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);
		parameters.setOutputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, false
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		// Verify that File Upload mode includes all 6 metadata columns
		assertThat(content, containsString("TABLE_NUM"));
		assertThat(content, containsString("FEATURE_ID"));
		assertThat(content, containsString("DISTRICT"));
		assertThat(content, containsString("MAP_ID"));
		assertThat(content, containsString("POLYGON_ID"));
		assertThat(content, containsString("LAYER_ID"));
		assertThat(content, containsString("PROJECTION_YEAR"));
	}

	@Test
	void testCSVYieldTableInputModelParametersMode_ExcludesMetadataColumns()
			throws AbstractProjectionRequestException, IOException {

		// Input Model Parameters mode: DO_ENABLE_PROJECTION_REPORT is included
		var parameters = testHelper.addSelectedOptions(
				new Parameters(), //
				Parameters.ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES, //
				Parameters.ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER, //
				Parameters.ExecutionOption.DO_ENABLE_PROJECTION_REPORT, // This triggers Input Model Parameters mode
				Parameters.ExecutionOption.DO_INCLUDE_FILE_HEADER
		);
		parameters.setYearStart(2025);
		parameters.setYearEnd(2030);
		parameters.setOutputFormat(Parameters.OutputFormat.CSV_YIELD_TABLE);

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);

		var polygonInputStream = TestUtils.makeInputStream(
				//
				POLYGON_CSV_HEADER_LINE,
				"13919428,093C090,94833422,DQU,UNK,UNK,V,UNK,0.6,10,3,HE,35,8,,MS,14,50.0,1.000,NP,V,T,U,TC,SP,2013,2013,60.0,,,,,,,,,,TC,100,,,,"
		);
		var layersInputStream = TestUtils.makeInputStream(
				//
				LAYER_CSV_HEADER_LINE,
				"13919428,14321066,093C090,94833422,1,P,,1,,,,20,10.000010,300,PLI,60.00,SX,40.00,,,,,,,,,180,18.00,180,23.00,,,,,,,,"
		);

		var polygonStream = new HcsvPolygonStream(context, polygonInputStream, layersInputStream);

		var polygon = polygonStream.getNextPolygon();

		var yieldTable = YieldTable.of(context);
		try {
			yieldTable.startGeneration();

			var state = new PolygonProjectionState();
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());

			var vdypPolygonStreamFile = testHelper.getResourceFile(relativeResourcePath, "vp_grow.dat");
			var vdypPolygonStream = Files.newInputStream(vdypPolygonStreamFile);
			var vdypSpeciesStreamFile = testHelper.getResourceFile(relativeResourcePath, "vs_grow.dat");
			var vdypSpeciesStream = Files.newInputStream(vdypSpeciesStreamFile);
			var vdypUtilizationsStreamFile = testHelper.getResourceFile(relativeResourcePath, "vu_grow.dat");
			var vdypUtilizationsStream = Files.newInputStream(vdypUtilizationsStreamFile);

			ProjectionResultsReader forwardReader = new TestProjectionResultsReader(
					testHelper, vdypPolygonStream, vdypSpeciesStream, vdypUtilizationsStream
			);
			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, ProjectionTypeCode.PRIMARY, forwardReader, backReader);

			for (var layerReportingInfo : polygon.getReportingInfo().getLayerReportingInfos().values()) {
				var layer = layerReportingInfo.getLayer();
				if (state.layerWasProjected(layer)) {
					yieldTable.generateYieldTableForPolygonLayer(
							polygon, projectionResults, state, layerReportingInfo, false
					);
				}
			}
		} finally {
			yieldTable.endGeneration();
			yieldTable.close();
		}

		var content = new String(yieldTable.getAsStream().readAllBytes());

		// Verify that Input Model Parameters mode EXCLUDES the 6 metadata columns
		assertThat(content, not(containsString("TABLE_NUM")));
		assertThat(content, not(containsString("FEATURE_ID")));
		assertThat(content, not(containsString("DISTRICT")));
		assertThat(content, not(containsString("MAP_ID")));
		assertThat(content, not(containsString("LAYER_ID")));
		assertThat(content, not(containsString("PROJECTION_YEAR")));

		assertThat(content, containsString("PRJ_TOTAL_AGE"));
		assertThat(content, containsString("SPECIES_1_CODE"));
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputCopiesPredictedValuesToStandAndLeadingSpecies()
			throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = testHelper.buildStandWithLeadingSpecies();
			var leadingSpecies = stand.getSpeciesByPercent().get(0);

			yieldTable.copyPredictedSIAndHeightIfNotInput(stand, testHelper.predictedLayerYields(75.0, 24.5, 18.2));

			assertThat(stand.getSpeciesGroup().getTotalAge(), is(75.0));
			assertThat(stand.getSpeciesGroup().getDominantHeight(), is(24.5));
			assertThat(stand.getSpeciesGroup().getSiteIndex(), is(18.2));
			assertThat(leadingSpecies.getTotalAge(), is(75.0));
			assertThat(leadingSpecies.getDominantHeight(), is(24.5));
			assertThat(leadingSpecies.getSiteIndex(), is(18.2));
		}
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputDoesNotOverwriteSuppliedValues()
			throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = testHelper.buildStandWithLeadingSpecies();
			var leadingSpecies = stand.getSpeciesByPercent().get(0);

			stand.getSpeciesGroup().setTotalAge(50.0);
			stand.getSpeciesGroup().setDominantHeight(10.0);
			stand.getSpeciesGroup().setSiteIndex(12.0);
			leadingSpecies.setTotalAge(45.0);
			leadingSpecies.setDominantHeight(9.0);
			leadingSpecies.setSiteIndex(11.0);

			yieldTable.copyPredictedSIAndHeightIfNotInput(stand, testHelper.predictedLayerYields(75.0, 24.5, 18.2));

			assertThat(stand.getSpeciesGroup().getTotalAge(), is(50.0));
			assertThat(stand.getSpeciesGroup().getDominantHeight(), is(10.0));
			assertThat(stand.getSpeciesGroup().getSiteIndex(), is(12.0));
			assertThat(leadingSpecies.getTotalAge(), is(45.0));
			assertThat(leadingSpecies.getDominantHeight(), is(9.0));
			assertThat(leadingSpecies.getSiteIndex(), is(11.0));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsInfersAgeAndHeightFromStandSiteData() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 42.0, 10.0);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertFalse(layerYields.bYieldsPredicted());
			assertThat(layerYields.speciesAge(), is(42.0));
			assertThat(layerYields.dominantHeight(), closeTo(34.94531, 0.00001));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsReturnsZeroesWhenStandMissing() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var layerYields = yieldTable.getUnprojectedStandYields(null, null, 2020);

			assertThat(layerYields.speciesAge(), is(0.0));
			assertThat(layerYields.dominantHeight(), is(0.0));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsReturnsEmptyHeightWhenStandAgeUnavailable()
			throws AbstractProjectionRequestException {

		// vdyp7intpolystats.c lines 4438 - 4444: without a species age the height can not be computed and is -9, so
		// the yield table reports it as blank (e.g. a secondary species supplied with a height of 0 and no age).
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, null, SiteIndexEquation.SI_PLI_NIGHGI97, 42.0, 10.0);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), is(0.0));
			assertThat(layerYields.dominantHeight(), is(Vdyp7Constants.EMPTY_DECIMAL));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsReturnsZeroesWhenSiteCurveUnavailable()
			throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_NO_EQUATION, 42.0, 10.0);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), is(0.0));
			assertThat(layerYields.dominantHeight(), is(0.0));
		}
	}

	@ParameterizedTest
	@CsvSource(
		{ "1.35, , 2020, 42.0", // low site index, reference year
				"1.99, , 2020, 42.0", // just below the threshold
				"0.5, , 2020, 42.0", // below 1.3 m, which SiteIndex2Height would reject
				", , 2020, 42.0", // site index treated as missing
				"1.35, 10.0, 2020, 42.0", // years to breast height supplied
				", , 2040, 62.0", // after the reference year
				", , 1990, 12.0", // before the reference year
				", , 1950, 0.0" // before the species was established: the age is clamped at 0
		}
	)
	void testGetUnprojectedStandYieldsUsesInputHeightAndClampsAgeWhenSiteIndexMissingOrLow(
			Double siteIndex, Double yearsToBreastHeight, int calendarYear, double expectedAge
	) throws AbstractProjectionRequestException {

		// V7Int_AgeSIToHt: with a site index below 2.0, the projected height is the height at input in every year.
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(
					2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, siteIndex, yearsToBreastHeight
			);
			stand.getSpeciesGroup().setDominantHeight(1.5);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, calendarYear);

			assertFalse(layerYields.bYieldsPredicted());
			assertThat(layerYields.speciesAge(), closeTo(expectedAge, 1e-9));
			assertThat(layerYields.dominantHeight(), closeTo(1.5, 1e-9));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsComputesHeightWhenSiteIndexAtThreshold()
			throws AbstractProjectionRequestException {

		// A site index of exactly 2.0 is not low, so the height is computed from the site curve.
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 2.0, 10.0);
			stand.getSpeciesGroup().setDominantHeight(1.5);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), closeTo(42.0, 1e-9));
			assertThat(layerYields.dominantHeight(), closeTo(1.5703125, 1e-6));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsKeepsZeroInputHeightWhenSiteIndexLow() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 1.35, null);
			stand.getSpeciesGroup().setDominantHeight(0.0);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.dominantHeight(), closeTo(0.0, 1e-9));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsUsesNominalHeightWhenSiteIndexLowAndNoInputHeight()
			throws AbstractProjectionRequestException {

		// vdyp7intpolystats.c lines 4424 - 4435: VDYP7 reports 0.01 when V7Int_AgeSIToHt has no input height.
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 1.35, null);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), closeTo(42.0, 1e-9));
			assertThat(layerYields.dominantHeight(), closeTo(YieldTable.UNPROJECTED_NOMINAL_DOMINANT_HEIGHT, 1e-9));
			assertThat(layerYields.dominantHeight(), closeTo(0.01, 1e-9));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsIgnoresLowSiteIndexWithoutSiteCurve() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_NO_EQUATION, 1.35, null);
			stand.getSpeciesGroup().setDominantHeight(1.5);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), closeTo(0.0, 1e-9));
			assertThat(layerYields.dominantHeight(), closeTo(0.0, 1e-9));
		}
	}

	@Test
	void testGetUnprojectedStandYieldsReturnsEmptyHeightWhenSiteIndexLowAndAgeUnknown()
			throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, null, SiteIndexEquation.SI_PLI_NIGHGI97, 1.35, null);
			stand.getSpeciesGroup().setDominantHeight(1.5);

			var layerYields = yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020);

			assertThat(layerYields.speciesAge(), closeTo(0.0, 1e-9));
			assertThat(layerYields.dominantHeight(), is(Vdyp7Constants.EMPTY_DECIMAL));
		}
	}

	@ParameterizedTest
	@CsvSource({ "true, 1", "false, 0" })
	void testGetUnprojectedStandYieldsReportsTooShortForPrimaryLayerWhenSiteIndexLow(
			boolean isPrimaryLayer, int expectedMessages
	) throws AbstractProjectionRequestException {

		// vdyp7intpolystats.c lines 4399 - 4422: VDYP7 reports the input height as too short, for the primary layer.
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 1.35, null);
			stand.getSpeciesGroup().setDominantHeight(1.5);
			var layer = stand.getLayer();
			var polygon = layer.getPolygon();
			if (isPrimaryLayer) {
				polygon.setPrimaryLayer(layer);
			}

			yieldTable.getUnprojectedStandYields(layer, stand, 2020);

			var messages = polygon.getMessages().stream()
					.filter(m -> m.getKind() == PolygonMessageKind.SPECIES_TOO_SHORT).toList();
			assertThat(messages.size(), is(expectedMessages));
			if (isPrimaryLayer) {
				var message = messages.get(0);
				assertThat(message.getLayer(), is(layer));
				assertThat(message.getSeverity(), is(MessageSeverityCode.INFORMATION));
				assertThat(message.getReturnCode(), is(ReturnCode.ERROR_INVALIDSITEINFO));
				assertThat(
						message.getReportMessageText(),
						containsString(
								"Height \"1.5\" at stand age \"42\" is too short to generate yields for species \"P\""
						)
				);
			}
		}
	}

	@Test
	void testGetUnprojectedStandYieldsDoesNotReportTooShortForSuppressedSecondarySpecies()
			throws AbstractProjectionRequestException {

		// VDYP7 reports the suppression of a short secondary SP0 with the TOO_SHORT message code for the same stand
		// component, so the too short message is not reported again for that SP0.
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 1.35, null);
			stand.getSpeciesGroup().setDominantHeight(1.0);
			var layer = stand.getLayer();
			var polygon = layer.getPolygon();
			polygon.setPrimaryLayer(layer);
			polygon.addMessage(
					builder -> builder.details(
							ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
							PolygonMessageKind.SECONDARY_SPECIES_SUPRESSED, stand, 8.22, 185.0
					)
			);

			var layerYields = yieldTable.getUnprojectedStandYields(layer, stand, 2020);

			assertThat(layerYields.dominantHeight(), closeTo(1.0, 1e-9));
			assertThat(
					polygon.getMessages().stream().map(PolygonMessage::getKind).toList(),
					not(hasItem(PolygonMessageKind.SPECIES_TOO_SHORT))
			);
		}
	}

	@Test
	void testGetUnprojectedStandYieldsWrapsSiteIndexCalculationExceptions() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			// A site index of 5000 makes the height iteration exceed 999 m. A site index below 2.0 no longer reaches
			// SiteIndex2Height, so it can not be used to cause an error.
			var stand = buildStandWithProjectionSiteData(2020, 42.0, SiteIndexEquation.SI_PLI_NIGHGI97, 5000.0, 10.0);

			var exception = assertThrows(
					StandYieldCalculationException.class,
					() -> yieldTable.getUnprojectedStandYields(stand.getLayer(), stand, 2020)
			);

			assertThat(exception.getCause(), Matchers.instanceOf(NoAnswerException.class));
		}
	}

	@Test
	void testClampInvalidDominantHeightUsesNominalHeightForNegativeValues() throws AbstractProjectionRequestException {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			assertThat(yieldTable.clampInvalidDominantHeight(-1.0), is(0.1));
			assertThat(yieldTable.clampInvalidDominantHeight(2.5), is(2.5));
		}
	}

	private static final SiteIndexEquation REPROJECT_CURVE = SiteIndexEquation.SI_PLI_NIGHGI97;
	private static final double REPROJECT_SITE_INDEX = 42.0;
	private static final double REPROJECT_YTBH = 10.0;
	private static final double REPROJECT_HEIGHT_AT_42 = 34.94531;
	private static final double PROJECTED_HEIGHT = 20.0;

	@Test
	void testReprojectHeightNullStandUsesLeadingSp0() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), null, 2020, reprojectYields(42.0));

			assertThat(result.speciesAge(), is(42.0));
			assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
		}
	}

	@Test
	void testReprojectHeightRecomputesNegativeSpeciesAge() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2030, reprojectYields(-9.0));

			assertThat(result.speciesAge(), is(52.0));
			assertThat(result.dominantHeight(), closeTo(expectedReprojectedHeight(52.0), 0.00001));
		}
	}

	@Test
	void testReprojectHeightKeepsValidSpeciesAge() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2030, reprojectYields(60.0));

			assertThat(result.speciesAge(), is(60.0));
			assertThat(result.dominantHeight(), closeTo(expectedReprojectedHeight(60.0), 0.00001));
		}
	}

	@Test
	void testReprojectHeightComputesAndStoresMissingYearsToBreastHeight() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			// Growth intercept curves cannot compute years to breast height, so use a conventional curve.
			var curve = SiteIndexEquation.SI_PLI_THROWER;
			var siteIndex = 20.0;
			var stand = buildReprojectionStand(42.0, curve, siteIndex, null, 30.0);
			var expectedYtbh = SiteTool.yearsToBreastHeight(curve, siteIndex);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(42.0));

			assertThat(stand.getSpeciesGroup().getYearsToBreastHeight(), is(expectedYtbh));
			assertThat(
					result.dominantHeight(),
					closeTo(
							SiteTool.ageAndSiteIndexToHeight(
									curve, 42.0, SiteIndexAgeType.SI_AT_TOTAL, siteIndex, expectedYtbh
							), 0.00001
					)
			);
		}
	}

	@Test
	void testReprojectHeightWithoutSiteIndexReturnsEmptyHeight() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, null, REPROJECT_YTBH, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(42.0));

			assertThat(result.speciesAge(), is(42.0));
			assertThat(result.dominantHeight(), is(-9.0));
		}
	}

	@Test
	void testReprojectHeightWithoutSiteCurveReturnsEmptyHeight() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var noEquationStand = buildReprojectionStand(
					42.0, SiteIndexEquation.SI_NO_EQUATION, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0
			);
			var nullCurveStand = buildReprojectionStand(42.0, null, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

			var noEquationResult = yieldTable
					.reprojectHeight(noEquationStand.getLayer(), noEquationStand, 2020, reprojectYields(42.0));
			var nullCurveResult = yieldTable
					.reprojectHeight(nullCurveStand.getLayer(), nullCurveStand, 2020, reprojectYields(42.0));

			assertThat(noEquationResult.dominantHeight(), is(-9.0));
			assertThat(nullCurveResult.dominantHeight(), is(-9.0));
		}
	}

	@Test
	void testReprojectHeightWithoutAnyAgeReturnsEmptyHeight() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(null, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(-9.0));

			assertThat(result.speciesAge(), is(-9.0));
			assertThat(result.dominantHeight(), is(-9.0));
		}
	}

	@Test
	void testReprojectHeightCopiesAllOtherYieldFields() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);
			var original = new LayerYields(
					true, true, "PL", 2020, 42.0, PROJECTED_HEIGHT, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0,
					13.0, 14.0, 15.0, 16
			);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, original);

			assertThat(
					result,
					is(
							new LayerYields(
									true, true, "PL", 2020, 42.0, result.dominantHeight(), 3.0, 4.0, 5.0, 6.0, 7.0, 8.0,
									9.0, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16
							)
					)
			);
			assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
		}
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputReturnsTrueWhenFilledIn() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = testHelper.buildStandWithLeadingSpecies();
			var leadingSpecies = stand.getSpeciesByPercent().get(0);

			assertTrue(
					yieldTable.copyPredictedSIAndHeightIfNotInput(
							stand, testHelper.predictedLayerYields(75.0, 24.5, 18.2)
					)
			);

			assertThat(stand.getSpeciesGroup().getTotalAge(), is(75.0));
			assertThat(stand.getSpeciesGroup().getDominantHeight(), is(24.5));
			assertThat(stand.getSpeciesGroup().getSiteIndex(), is(18.2));
			assertThat(leadingSpecies.getTotalAge(), is(75.0));
			assertThat(leadingSpecies.getDominantHeight(), is(24.5));
			assertThat(leadingSpecies.getSiteIndex(), is(18.2));
		}
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputReturnsFalseWhenHeightSupplied() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = testHelper.buildStandWithLeadingSpecies();
			stand.getSpeciesGroup().setTotalAge(50.0);
			stand.getSpeciesGroup().setDominantHeight(10.0);
			stand.getSpeciesGroup().setSiteIndex(12.0);

			assertFalse(
					yieldTable.copyPredictedSIAndHeightIfNotInput(
							stand, testHelper.predictedLayerYields(75.0, 24.5, 18.2)
					)
			);

			assertThat(stand.getSpeciesGroup().getTotalAge(), is(50.0));
			assertThat(stand.getSpeciesGroup().getDominantHeight(), is(10.0));
			assertThat(stand.getSpeciesGroup().getSiteIndex(), is(12.0));
		}
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputGuardsReturnFalse() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var unpredicted = new LayerYields(
					false, false, "P", 2030, 75.0, 24.5, 0.0, 18.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
					100.0, 0
			);

			assertFalse(
					yieldTable
							.copyPredictedSIAndHeightIfNotInput(null, testHelper.predictedLayerYields(75.0, 24.5, 18.2))
			);
			assertFalse(
					yieldTable
							.copyPredictedSIAndHeightIfNotInput(testHelper.buildStandWithLeadingSpecies(), unpredicted)
			);
			assertFalse(
					yieldTable.copyPredictedSIAndHeightIfNotInput(
							testHelper.buildStandWithLeadingSpecies(), testHelper.predictedLayerYields(75.0, -9.0, 18.2)
					)
			);
		}
	}

	@Test
	void testCopyPredictedSIAndHeightIfNotInputAcceptsZeroHeight() throws Exception {

		// vdyp7intpolystats.c line 4279: a projected height of zero is a valid height (fDomHeight >= 0.0).
		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = testHelper.buildStandWithLeadingSpecies();

			assertTrue(
					yieldTable
							.copyPredictedSIAndHeightIfNotInput(stand, testHelper.predictedLayerYields(75.0, 0.0, 18.2))
			);
			assertThat(stand.getSpeciesGroup().getDominantHeight(), is(0.0));
		}
	}

	@Test
	void testReprojectHeightWithLowSiteIndexKeepsInputHeightAndAddsMessage() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, 1.0, REPROJECT_YTBH, 5.0);
			var polygon = stand.getLayer().getPolygon();

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(42.0));

			assertThat(result.dominantHeight(), is(5.0));
			assertThat(
					polygon.getMessages().stream().map(PolygonMessage::getKind).toList(),
					hasItem(PolygonMessageKind.LOW_SITE_INDEX_WARNING)
			);
		}
	}

	@Test
	void testReprojectHeightWithLowSiteIndexAddsMessageOnce() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, 1.0, REPROJECT_YTBH, 5.0);
			var polygon = stand.getLayer().getPolygon();

			yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(42.0));
			yieldTable.reprojectHeight(stand.getLayer(), stand, 2030, reprojectYields(52.0));

			assertThat(
					polygon.getMessages().stream().filter(m -> m.getKind() == PolygonMessageKind.LOW_SITE_INDEX_WARNING)
							.count(),
					is(1L)
			);
		}
	}

	@Test
	void testReprojectHeightContinuesWhenYearsToBreastHeightCannotBeComputed() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			// Growth intercept curves cannot compute years to breast height.
			var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, null, 30.0);

			var result = yieldTable.reprojectHeight(stand.getLayer(), stand, 2020, reprojectYields(42.0));

			assertThat(result.speciesAge(), is(42.0));
			assertThat(result.dominantHeight(), is(-9.0));
			assertThat(stand.getSpeciesGroup().getYearsToBreastHeight(), Matchers.nullValue());
		}
	}

	@Test
	void testProjectedHeightMissingButSupplied() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var suppliedStand = buildReprojectionStand(
					42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0
			);
			var unsuppliedStand = buildReprojectionStand(
					42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, null
			);
			var missingHeight = reprojectYields(42.0).withSpeciesAgeAndDominantHeight(42.0, -9.0);
			var unpredicted = new LayerYields(
					false, false, "PL", 2020, 42.0, -9.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
					100.0, 0
			);

			assertTrue(yieldTable.projectedHeightMissingButSupplied(suppliedStand, missingHeight));
			assertFalse(yieldTable.projectedHeightMissingButSupplied(suppliedStand, reprojectYields(42.0)));
			assertFalse(yieldTable.projectedHeightMissingButSupplied(unsuppliedStand, missingHeight));
			assertFalse(yieldTable.projectedHeightMissingButSupplied(null, missingHeight));
			assertFalse(yieldTable.projectedHeightMissingButSupplied(suppliedStand, unpredicted));
		}
	}

	@Test
	void testObtainStandYieldDoesNotReprojectMissingPrimaryHeightOnFirstRequest() throws Exception {

		// VDYP7 only reprojects a missing height when it reuses the yields of the previous request, e.g. VDYP7 Back
		// writes no site information for non-primary species, so their height stays missing in back grown years.
		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var results = obtainReprojectionStandYields(
				ProjectionTypeCode.PRIMARY, stand, buildProjectedPolygon(null), new int[] { 42 }
		);

		assertTrue(results.get(0).bYieldsPredicted());
		assertThat(results.get(0).dominantHeight(), is(-9.0));
		assertThat(stand.getLayer().getLastRequestedYield(), is(new Layer.LastRequestedYield("PL", 2020)));
	}

	@Test
	void testObtainStandYieldReprojectsMissingPrimaryHeightWhenYieldsAreReused() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var results = obtainReprojectionStandYields(
				ProjectionTypeCode.PRIMARY, stand, buildProjectedPolygon(null), new int[] { 42, 42 }
		);

		assertThat(results.get(0).dominantHeight(), is(-9.0));
		assertTrue(results.get(1).bYieldsPredicted());
		assertThat(results.get(1).dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
	}

	@Test
	void testObtainStandYieldDoesNotReuseYieldsOfAnotherYear() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		// Age 41 is calendar year 2019, which has no projected polygon, so no yields are held after the first request
		// and the second request (2020) obtains fresh yields.
		var results = obtainReprojectionStandYields(
				ProjectionTypeCode.PRIMARY, stand, buildProjectedPolygon(null), new int[] { 41, 42 }
		);

		assertFalse(results.get(0).bYieldsPredicted());
		assertThat(results.get(1).dominantHeight(), is(-9.0));
	}

	@Test
	void testObtainStandYieldDoesNotReprojectMissingPrimaryHeightWithoutInputHeight() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, null);

		var result = obtainReprojectionStandYield(
				ProjectionTypeCode.PRIMARY, stand, true, true, 42, buildProjectedPolygon(null)
		);

		assertTrue(result.bYieldsPredicted());
		assertThat(result.dominantHeight(), is(-9.0));
	}

	@Test
	void testObtainStandYieldReprojectsVeteranHeight() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.VETERAN, stand, true);

		assertTrue(result.bYieldsPredicted());
		assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
	}

	@Test
	void testObtainStandYieldDoesNotReprojectPrimaryHeight() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.PRIMARY, stand, true);

		assertTrue(result.bYieldsPredicted());
		assertThat(result.dominantHeight(), is(PROJECTED_HEIGHT));
	}

	@Test
	void testObtainStandYieldReprojectsPrimaryHeightAfterSiteFillIn() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, null);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.PRIMARY, stand, true);

		assertTrue(result.bYieldsPredicted());
		assertThat(stand.getSpeciesGroup().getDominantHeight(), is(PROJECTED_HEIGHT));
		assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
	}

	@Test
	void testObtainStandYieldWithoutPredictedYieldsDoesNotReproject() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, null, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.VETERAN, stand, false);

		assertFalse(result.bYieldsPredicted());
		// getUnprojectedStandYields cannot compute a height without years to breast height; reprojection would
		// have computed and stored it.
		assertThat(result.dominantHeight(), is(0.0));
		assertThat(stand.getSpeciesGroup().getYearsToBreastHeight(), Matchers.nullValue());
	}

	@Test
	void testAdjustYieldsForProjectionTypeSetsVeteranAgeToRequestedAge() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var original = new LayerYields(
					true, true, "PL", 2020, 42.0, 20.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0,
					15.0, 16
			);

			var result = yieldTable.adjustYieldsForProjectionType(ProjectionTypeCode.VETERAN, 75, original);

			assertThat(
					result,
					is(
							new LayerYields(
									true, true, "PL", 2020, 75.0, 20.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0,
									12.0, 13.0, 14.0, 15.0, 16
							)
					)
			);
		}
	}

	@Test
	void testAdjustYieldsForProjectionTypeLeavesOtherProjectionTypesUnchanged() throws Exception {

		try (var yieldTable = testHelper.buildUnitYieldTable(TEST_PROJECTION_ID)) {
			var original = reprojectYields(42.0);

			for (var projectionType : new ProjectionTypeCode[] { ProjectionTypeCode.PRIMARY, ProjectionTypeCode.DEAD,
					ProjectionTypeCode.REGENERATION, ProjectionTypeCode.RESIDUAL, ProjectionTypeCode.DO_NOT_PROJECT,
					ProjectionTypeCode.UNKNOWN, null }) {
				assertThat(
						yieldTable.adjustYieldsForProjectionType(projectionType, 75, original),
						Matchers.sameInstance(original)
				);
			}
		}
	}

	@Test
	void testObtainStandYieldVeteranAgeMovesWithTimeWhileHeightStaysFrozen() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.VETERAN, stand, true, true, 60);

		assertTrue(result.bYieldsPredicted());
		assertThat(result.standYear(), is(2020));
		assertThat(result.speciesAge(), is(60.0));
		assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
	}

	@Test
	void testObtainStandYieldUnprojectedVeteranAgeMovesWithTime() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.VETERAN, stand, false, false, 60);

		assertFalse(result.bYieldsPredicted());
		assertThat(result.speciesAge(), is(60.0));
		assertThat(result.dominantHeight(), closeTo(REPROJECT_HEIGHT_AT_42, 0.00001));
	}

	@Test
	void testObtainStandYieldPrimaryAgeIsNotAdjusted() throws Exception {

		var stand = buildReprojectionStand(42.0, REPROJECT_CURVE, REPROJECT_SITE_INDEX, REPROJECT_YTBH, 30.0);

		var result = obtainReprojectionStandYield(ProjectionTypeCode.PRIMARY, stand, true, true, 42);

		assertThat(result.speciesAge(), is(42.0));
	}

	private LayerYields obtainReprojectionStandYield(
			ProjectionTypeCode projectionType, Stand stand, boolean includeProjectedPolygon
	) throws AbstractProjectionRequestException {
		return obtainReprojectionStandYield(projectionType, stand, true, includeProjectedPolygon, 42);
	}

	private LayerYields obtainReprojectionStandYield(
			ProjectionTypeCode projectionType, Stand stand, boolean layerWasProjected, boolean includeProjectedPolygon,
			int ageToRequest
	) throws AbstractProjectionRequestException {
		return obtainReprojectionStandYield(
				projectionType, stand, layerWasProjected, includeProjectedPolygon, ageToRequest, buildProjectedPolygon()
		);
	}

	private LayerYields obtainReprojectionStandYield(
			ProjectionTypeCode projectionType, Stand stand, boolean layerWasProjected, boolean includeProjectedPolygon,
			int ageToRequest, VdypPolygon projectedPolygon
	) throws AbstractProjectionRequestException {
		return obtainReprojectionStandYields(
				projectionType, stand, layerWasProjected, includeProjectedPolygon, projectedPolygon,
				new int[] { ageToRequest }
		).get(0);
	}

	private List<LayerYields> obtainReprojectionStandYields(
			ProjectionTypeCode projectionType, Stand stand, VdypPolygon projectedPolygon, int[] agesToRequest
	) throws AbstractProjectionRequestException {
		return obtainReprojectionStandYields(projectionType, stand, true, true, projectedPolygon, agesToRequest);
	}

	/**
	 * Requests the yields of <code>stand</code> at each of <code>agesToRequest</code> in turn, with the same row
	 * context and yield table, as successive requests of one yield table row would.
	 */
	private List<LayerYields> obtainReprojectionStandYields(
			ProjectionTypeCode projectionType, Stand stand, boolean layerWasProjected, boolean includeProjectedPolygon,
			VdypPolygon projectedPolygon, int[] agesToRequest
	) throws AbstractProjectionRequestException {

		var parameters = testHelper.addSelectedOptions(new Parameters().ageStart(0).ageEnd(100));
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, TEST_PROJECTION_ID, parameters, false);
		context.getParams().setUtils(Map.of(SP0Name.PL, UtilizationClassSet._7_5));

		var layer = stand.getLayer();
		layer.setAssignedProjectionType(projectionType);

		var state = new PolygonProjectionState();
		state.setProcessingResults(ProjectionStageCode.Initial, projectionType, Optional.empty());
		if (layerWasProjected) {
			state.setProcessingResults(ProjectionStageCode.Forward, projectionType, Optional.empty());
		}
		var rowContext = YieldTableRowContext.of(context, layer.getPolygon(), state, null);

		Map<Integer, VdypPolygon> projections = includeProjectedPolygon ? Map.of(2020, projectedPolygon) : Map.of();

		try (var yieldTable = YieldTable.of(context)) {
			var results = new ArrayList<LayerYields>();
			for (int ageToRequest : agesToRequest) {
				results.add(yieldTable.obtainStandYield(rowContext, projections, layer, stand, ageToRequest));
			}
			return results;
		}
	}

	private VdypPolygon buildProjectedPolygon() {
		return buildProjectedPolygon((float) PROJECTED_HEIGHT);
	}

	private VdypPolygon buildProjectedPolygon(Float projectedHeight) {
		return VdypPolygon.build(pb -> {
			pb.polygonIdentifier("Test", 2020);
			pb.biogeoclimaticZone(new BecDefinition("CWH", Region.COASTAL, "Coastal Western Hemlock"));
			pb.forestInventoryZone("A");
			pb.percentAvailable(100.0f);

			pb.addLayer(lb -> {
				lb.layerType(LayerType.PRIMARY);

				lb.addSpecies(sb -> {
					sb.genus("PL", 1);
					sb.percentGenus(100.0f);
					sb.isPrimary(true);
					sb.addSite(site -> {
						site.ageTotal(42.0f);
						if (projectedHeight != null) {
							site.height(projectedHeight);
						}
						site.siteIndex((float) REPROJECT_SITE_INDEX);
						site.siteCurveNumber(REPROJECT_CURVE.n());
					});
				});
			});
		});
	}

	private Stand buildReprojectionStand(
			Double totalAge, SiteIndexEquation siteCurve, Double siteIndex, Double yearsToBreastHeight,
			Double dominantHeight
	) {
		var stand = buildStandWithProjectionSiteData("PL", 2020, totalAge, siteCurve, siteIndex, yearsToBreastHeight);
		if (dominantHeight != null) {
			stand.getSpeciesGroup().setDominantHeight(dominantHeight);
		}

		var leadingSpecies = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(100.0).build();
		stand.addSp64(leadingSpecies);
		stand.getLayer().addSp64(leadingSpecies);
		ModelTestAccess.buildSiteSpecies(stand.getLayer());

		return stand;
	}

	private LayerYields reprojectYields(double speciesAge) {
		return new LayerYields(
				true, true, "PL", 2020, speciesAge, PROJECTED_HEIGHT, 0.0, REPROJECT_SITE_INDEX, 0.0, 0.0, 0.0, 0.0,
				0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 100.0, REPROJECT_CURVE.n()
		);
	}

	private double expectedReprojectedHeight(double age) throws CommonCalculatorException {
		return SiteTool.ageAndSiteIndexToHeight(
				REPROJECT_CURVE, age, SiteIndexAgeType.SI_AT_TOTAL, REPROJECT_SITE_INDEX, REPROJECT_YTBH
		);
	}

	private Stand buildStandWithProjectionSiteData(
			Integer referenceYear, Double totalAge, SiteIndexEquation siteCurve, Double siteIndex,
			Double yearsToBreastHeight
	) {
		return buildStandWithProjectionSiteData(
				"P", referenceYear, totalAge, siteCurve, siteIndex, yearsToBreastHeight
		);
	}

	private Stand buildStandWithProjectionSiteData(
			String sp0Code, Integer referenceYear, Double totalAge, SiteIndexEquation siteCurve, Double siteIndex,
			Double yearsToBreastHeight
	) {
		var polygonBuilder = new Polygon.Builder();
		if (referenceYear != null) {
			polygonBuilder.referenceYear(referenceYear);
		}

		var polygon = polygonBuilder.build();
		var layer = new Layer.Builder().polygon(polygon).layerId("Test").build();
		var stand = new Stand.Builder().layer(layer).sp0Code(sp0Code).build();

		var speciesGroupBuilder = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(100.0);
		if (totalAge != null) {
			speciesGroupBuilder.totalAge(totalAge);
		}
		if (siteCurve != null) {
			speciesGroupBuilder.siteCurve(siteCurve);
		}
		if (siteIndex != null) {
			speciesGroupBuilder.siteIndex(siteIndex);
		}

		stand.addSpeciesGroup(speciesGroupBuilder.build(), layer.getSp0sAsSupplied().size());
		layer.addStand(stand);

		if (yearsToBreastHeight != null) {
			stand.getSpeciesGroup().setYearsToBreastHeight(yearsToBreastHeight);
		}

		return stand;
	}

}
