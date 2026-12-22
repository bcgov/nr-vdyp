package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.easymock.EasyMock.capture;
import static org.easymock.EasyMock.same;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.easymock.Capture;
import org.easymock.EasyMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.AbstractProjectionRequestException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonExecutionException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.io.write.VriStartOutputWriter;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProgressFrequency;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvPolygonStream;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.History;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonMessage;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Species;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.SpeciesReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Vdyp7Constants;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.InventoryStandard;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.YieldTable;
import ca.bc.gov.nrs.vdyp.exceptions.BecMissingException;
import ca.bc.gov.nrs.vdyp.exceptions.BreastHeightAgeLowException;
import ca.bc.gov.nrs.vdyp.exceptions.CrownClosureLowException;
import ca.bc.gov.nrs.vdyp.exceptions.HeightLowException;
import ca.bc.gov.nrs.vdyp.exceptions.IncorrectLayerCodesException;
import ca.bc.gov.nrs.vdyp.exceptions.LayerMissingException;
import ca.bc.gov.nrs.vdyp.exceptions.LayerSpeciesDoNotSumTo100PercentException;
import ca.bc.gov.nrs.vdyp.exceptions.ProjectMaxBeyondReferenceException;
import ca.bc.gov.nrs.vdyp.exceptions.ResultBaseAreaLowException;
import ca.bc.gov.nrs.vdyp.exceptions.SiteIndexLowException;
import ca.bc.gov.nrs.vdyp.exceptions.StandProcessingException;
import ca.bc.gov.nrs.vdyp.exceptions.TotalAgeLowException;
import ca.bc.gov.nrs.vdyp.exceptions.UnsupportedModeException;
import ca.bc.gov.nrs.vdyp.model.LayerType;
import ca.bc.gov.nrs.vdyp.model.PolygonMode;
import ca.bc.gov.nrs.vdyp.si32.vdyp.VdypMethods;

public class PolygonProjectionRunnerTest {
	History history;
	PolygonReportingInfo polygonReportingInfo;
	Polygon polygon;
	Layer layer;
	Parameters params;

	@BeforeEach
	void setup() {
		history = new History.Builder().build();
		polygonReportingInfo = new PolygonReportingInfo.Builder().featureId(13919428).polygonNumber(13919428L)
				.mapSheet("1").mapQuad("0").mapSubQuad("0").nonProdDescriptor("").district(null).referenceYear(2024)
				.build();
		polygon = new Polygon.Builder().featureId(13919428).polygonNumber(13919428L).referenceYear(2024)
				.inventoryStandard(InventoryStandard.FIP).history(history).becZone("MS")
				.reportingInfo(polygonReportingInfo).build();
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		params = new Parameters().ageStart(0).ageEnd(190).progressFrequency(ProgressFrequency.FrequencyKind.POLYGON)
				.addSelectedExecutionOptionsItem(Parameters.ExecutionOption.DO_ENABLE_PROGRESS_LOGGING);

	}

	void addStand(String speciesCode, double percent, double age, double height) {
		addStand(layer, speciesCode, percent, age, height);
	}

	void addStand(Layer layer, String speciesCode, double percent, Double age, Double height) {
		var stand = new Stand.Builder().layer(layer).sp0Code(VdypMethods.getVDYP7Species(speciesCode)).build();
		var sp0 = new Species.Builder().stand(stand).speciesCode(VdypMethods.getVDYP7Species(speciesCode))
				.speciesPercent(0).build();
		stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());

		layer.addStand(stand);
		var sp64 = new Species.Builder().stand(stand).speciesCode(speciesCode).speciesPercent(percent).totalAge(age)
				.dominantHeight(height).build();
		stand.addSp64(sp64);
		layer.addSp64(sp64);
		var layerReportingInfo = new LayerReportingInfo.Builder() //
				.layer(layer) //
				.sourceLayerID(0) //
				.build();

		polygonReportingInfo.getLayerReportingInfos().put(layerReportingInfo.getLayerID(), layerReportingInfo);
		var speciesReportingInfoList = new ArrayList<SpeciesReportingInfo>();

		var speciesReportingInfo = new SpeciesReportingInfo.Builder() //
				.sp64Name(speciesCode) //
				.sp64Percent(percent) //
				.asSuppliedIndex(1) //
				.build();

		speciesReportingInfoList.add(speciesReportingInfo);

		layerReportingInfo.setSpeciesReportingInfos(speciesReportingInfoList);

	}

	@Test
	void testUnsupportedSpeciesFIPStart() throws AbstractProjectionRequestException, IOException {
		// 100% keeps the projection type enabled; a disabled projection type does not run FIPSTART (as in VDYP7).
		addStand("PL", 100.0, 8.0, 10.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var componentRunner = new RealComponentRunner();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		assertThrows(PolygonExecutionException.class, unit::project);

	}

	@Test
	void testInitialProcessingWithoutNonForestDescriptorOrSpecies() throws Exception {
		var context = setupNonForestDescriptorLayer(null);
		performInitialProcessing(context, EasyMock.createMock(ComponentRunner.class));

		assertThat(nonForestDescriptorMessages(), empty());
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(false));
	}

	@Test
	void testInitialProcessingWithNonForestDescriptorWithoutSpecies() throws Exception {
		var context = setupNonForestDescriptorLayer("NFD");
		performInitialProcessing(context, EasyMock.createMock(ComponentRunner.class));

		assertThat(
				nonForestDescriptorMessages(),
				contains(
						allOf(
								hasProperty("polygon", sameInstance(polygon)),
								hasProperty("layer", sameInstance(layer)),
								hasProperty("returnCode", is(ReturnCode.ERROR_INVALIDSITEINFO)),
								hasProperty("severity", is(MessageSeverityCode.WARNING)),
								hasProperty("simpleMessageText", containsString("NFD"))
						)
				)
		);
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(false));
	}

	@Test
	void testInitialProcessingWithoutNonForestDescriptorWithSpecies() throws Exception {
		var context = setupNonForestDescriptorLayer(null);
		performInitialProcessingWithSpecies(context);

		assertThat(nonForestDescriptorMessages(), empty());
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(true));
	}

	@Test
	void testInitialProcessingWithNonForestDescriptorAndSpecies() throws Exception {
		var context = setupNonForestDescriptorLayer("NFD");
		performInitialProcessingWithSpecies(context);

		assertThat(nonForestDescriptorMessages(), empty());
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(true));
	}

	private ProjectionContext setupNonForestDescriptorLayer(String nonForestDescriptor) throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).nonForestDescriptor(nonForestDescriptor)
				.estimatedSiteIndexSpecies("PL").estimatedSiteIndex(5.0).build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		return new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
	}

	private void performInitialProcessingWithSpecies(ProjectionContext context) throws Exception {
		addStand("PL", 100.0, 8.0, 10.0);
		polygon.doCompleteDefinition(context);
		ComponentRunner componentRunner = EasyMock.createMock(ComponentRunner.class);
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		performInitialProcessing(context, componentRunner);
	}

	private void performInitialProcessing(ProjectionContext context, ComponentRunner componentRunner) throws Exception {
		EasyMock.replay(componentRunner);
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);
		unit.buildPolygonProjectionExecutionStructure();
		unit.performInitialProcessing();
		EasyMock.verify(componentRunner);
	}

	private List<PolygonMessage> nonForestDescriptorMessages() {
		return polygon.getMessages().stream()
				.filter(message -> message.getKind() == PolygonMessageKind.LAYER_NON_FOREST_DESC).toList();
	}

	static List<Arguments> yieldTableGenerationExceptions() {
		return List.of(
				Arguments.of(new YieldTableGenerationException("yield table generation failed")),
				Arguments.of(new IllegalStateException("unexpected generation failure"))
		);
	}

	@Test
	void testGenerateYieldTablesForPolygon() throws Exception {
		var context = setupYieldTableProjection();
		ComponentRunner componentRunner = EasyMock.createStrictMock(ComponentRunner.class);
		var initialState = expectSuccessfulProjection(componentRunner);
		Capture<PolygonProjectionState> yieldTableState = EasyMock.newCapture();
		componentRunner.generateYieldTables(same(context), same(polygon), capture(yieldTableState));
		EasyMock.expectLastCall().once();
		EasyMock.replay(componentRunner);
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		unit.project();

		verifyYieldTableGeneration(componentRunner, initialState, yieldTableState);
	}

	@ParameterizedTest
	@MethodSource("yieldTableGenerationExceptions")
	void testGenerateYieldTablesForPolygonException(Exception failure) throws Exception {
		var context = setupYieldTableProjection();
		ComponentRunner componentRunner = EasyMock.createStrictMock(ComponentRunner.class);
		var initialState = expectSuccessfulProjection(componentRunner);
		Capture<PolygonProjectionState> yieldTableState = EasyMock.newCapture();
		componentRunner.generateYieldTables(same(context), same(polygon), capture(yieldTableState));
		EasyMock.expectLastCall().andThrow(failure).once();
		EasyMock.replay(componentRunner);
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		var actual = assertThrows(YieldTableGenerationException.class, unit::project);

		if (failure instanceof YieldTableGenerationException) {
			assertThat(actual, sameInstance(failure));
		} else {
			assertThat(actual.getCause(), sameInstance(failure));
			assertThat(actual.getMessage(), containsString("Polygon " + polygon.getFeatureId()));
			assertThat(actual.getMessage(), containsString(failure.getMessage()));
		}
		verifyYieldTableGeneration(componentRunner, initialState, yieldTableState);
	}

	@Test
	void testPolygonIsNotProjectedWhenAgeRangeIsUnknown() throws Exception {
		polygon = new Polygon.Builder().featureId(13919428).polygonNumber(13919428L).referenceYear(2024)
				.inventoryStandard(InventoryStandard.FIP).history(history).becZone("MS").percentStockable(85.0)
				.reportingInfo(polygonReportingInfo).build();
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		addStand(layer, "PL", 100.0, null, null);
		params.addSelectedExecutionOptionsItem(
				Parameters.ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES
		);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);

		// The start model leaves the projection type enabled, so only the unknown range prevents the projection.
		ComponentRunner componentRunner = EasyMock.createStrictMock(ComponentRunner.class);
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			state.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		componentRunner.generateYieldTables(same(context), same(polygon), EasyMock.anyObject());
		EasyMock.expectLastCall().once();
		EasyMock.replay(componentRunner);

		PolygonProjectionRunner.of(polygon, context, componentRunner).project();

		EasyMock.verify(componentRunner);
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(true));
		assertThat(
				polygon.getMessages(),
				hasItem(
						allOf(
								hasProperty("polygon", sameInstance(polygon)), hasProperty("layer", nullValue()),
								hasProperty("kind", is(PolygonMessageKind.POLYGON_AGE_RANGE_UNKNOWN)),
								hasProperty("returnCode", is(ReturnCode.ERROR_INVALIDSITEINFO)),
								hasProperty("severity", is(MessageSeverityCode.ERROR))
						)
				)
		);
	}

	private Capture<PolygonProjectionState> expectSuccessfulProjection(ComponentRunner componentRunner)
			throws PolygonExecutionException {
		Capture<PolygonProjectionState> initialState = EasyMock.newCapture();
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(initialState));
		EasyMock.expectLastCall().andAnswer(() -> {
			initialState.getValue()
					.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		componentRunner.runAdjust(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		componentRunner.runForward(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			assertThat(state, sameInstance(initialState.getValue()));
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		return initialState;
	}

	private void verifyYieldTableGeneration(
			ComponentRunner componentRunner, Capture<PolygonProjectionState> initialState,
			Capture<PolygonProjectionState> yieldTableState
	) {
		EasyMock.verify(componentRunner);
		assertThat(yieldTableState.getValue(), sameInstance(initialState.getValue()));
		assertThat(yieldTableState.getValue().getStartAge(ProjectionTypeCode.PRIMARY), is(80.0));
		assertThat(yieldTableState.getValue().getEndAge(ProjectionTypeCode.PRIMARY), is(190.0));
	}

	@Test
	void testGenerateYieldTablesSkippedWhenInitialProcessingThrows() throws Exception {
		var context = setupYieldTableProjection();
		ComponentRunner componentRunner = EasyMock.createStrictMock(ComponentRunner.class);
		var failure = new PolygonExecutionException(polygon.getFeatureId(), "initial processing failed");
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andThrow(failure).once();
		// No yield-table generation (or other component call) is expected after the failure.
		EasyMock.replay(componentRunner);
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		var actual = assertThrows(PolygonExecutionException.class, unit::project);

		assertThat(actual, sameInstance(failure));
		EasyMock.verify(componentRunner);
	}

	private ProjectionContext setupYieldTableProjection() throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		addStand("PL", 100.0, 80.0, 25.0);
		params.ageStart(80).ageEnd(190);
		params.addSelectedExecutionOptionsItem(Parameters.ExecutionOption.FORWARD_GROW_ENABLED);
		params.addExcludedExecutionOptionsItem(Parameters.ExecutionOption.BACK_GROW_ENABLED);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		return context;
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void testForwardGrowthOption(boolean forwardEnabled) throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		addStand("PL", 100.0, 80.0, 25.0);
		if (forwardEnabled) {
			params.addSelectedExecutionOptionsItem(Parameters.ExecutionOption.FORWARD_GROW_ENABLED);
		} else {
			params.addExcludedExecutionOptionsItem(Parameters.ExecutionOption.FORWARD_GROW_ENABLED);
		}
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var em = EasyMock.createControl();
		ComponentRunner componentRunner = em.mock(ComponentRunner.class);
		var realComponentRunner = new RealComponentRunner();
		Capture<PolygonProjectionState> captureState = EasyMock.newCapture();
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			realComponentRunner.runFipStart(polygon, ProjectionTypeCode.PRIMARY, captureState.getValue());
			return null;
		});
		componentRunner.runAdjust(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			realComponentRunner.runAdjust(polygon, ProjectionTypeCode.PRIMARY, captureState.getValue());
			return null;
		});
		if (forwardEnabled) {
			componentRunner.runForward(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
			EasyMock.expectLastCall().andAnswer(() -> {
				realComponentRunner.runForward(polygon, ProjectionTypeCode.PRIMARY, captureState.getValue());
				return null;
			});
		}
		componentRunner.generateYieldTables(same(context), same(polygon), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			realComponentRunner.generateYieldTables(context, polygon, captureState.getValue());
			return null;
		});
		em.replay();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);
		context.startRun();
		unit.project();
		context.endRun();
		em.verify();
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 2 })
	void testForwardProcessingResultMessages(int result) throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put("1", layer);
		addStand("PL", 100.0, 80.0, 25.0);
		params.ageStart(80).ageEnd(190);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		ComponentRunner runner = EasyMock.createMock(ComponentRunner.class);
		var realRunner = new RealComponentRunner();
		runner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runFipStart(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runAdjust(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runAdjust(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runForward(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			state.setProcessingResults(
					ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY,
					result == 0 ? Optional.empty()
							: Optional.of(
									result == 1 ? new ProjectMaxBeyondReferenceException()
											: new IOException("forward failed")
							)
			);
			return null;
		});
		// A forward processing message must still allow yield-table generation.
		runner.generateYieldTables(same(context), same(polygon), EasyMock.anyObject());
		EasyMock.replay(runner);
		PolygonProjectionRunner.of(polygon, context, runner).project();
		EasyMock.verify(runner);
		var messages = polygon.getMessages().stream()
				.filter(
						m -> m.getKind() == PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX
								|| m.getKind() == PolygonMessageKind.ERROR_PROJECTING_FORWARD
				).toList();
		assertThat(messages.size(), is(result == 0 ? 0 : 1));
		if (result != 0) {
			var message = messages.get(0);
			assertThat(message.getLayer(), sameInstance(layer));
			assertThat(message.getPolygon(), sameInstance(polygon));
			assertThat(
					message.getSeverity(), is(result == 1 ? MessageSeverityCode.WARNING : MessageSeverityCode.ERROR)
			);
			assertThat(message.getReturnCode(), is(result == 1 ? ReturnCode.SUCCESS : ReturnCode.ERROR_INTERNALERROR));
			assertThat(
					message.getKind(),
					is(
							result == 1 ? PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX
									: PolygonMessageKind.ERROR_PROJECTING_FORWARD
					)
			);
			assertThat(
					message.getReportMessageText(),
					is(
							result == 1
									? "WARN: Unable to Project Stand forward beyond \"400\" years from stand reference age."
									: "ERR: Unable to Project Stand over age range: \"2024\" to \"2134\". Forward Exception: forward failed"
					)
			);
		}
	}

	/**
	 * VDYP7CORE_RunVDYPModel limits Forward to 400 years beyond the measurement year and reports the truncation as a
	 * warning when Forward otherwise succeeds.
	 */
	@Test
	void testForwardTruncationMessage() throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put("1", layer);
		addStand("PL", 100.0, 80.0, 25.0);
		// Stand age 80 in 2024; age 600 is 520 years after the measurement year.
		params.ageStart(80).ageEnd(600);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		ComponentRunner runner = EasyMock.createMock(ComponentRunner.class);
		var realRunner = new RealComponentRunner();
		runner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runFipStart(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runAdjust(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runAdjust(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runForward(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		runner.generateYieldTables(same(context), same(polygon), EasyMock.anyObject());
		EasyMock.replay(runner);
		PolygonProjectionRunner.of(polygon, context, runner).project();
		EasyMock.verify(runner);
		var messages = polygon.getMessages().stream()
				.filter(m -> m.getKind() == PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX).toList();
		assertThat(messages.size(), is(1));
		var message = messages.get(0);
		assertThat(message.getLayer(), sameInstance(layer));
		assertThat(message.getSeverity(), is(MessageSeverityCode.WARNING));
		assertThat(
				message.getReportMessageText(),
				is("WARN: Unable to Project Stand forward beyond \"400\" years from stand reference age.")
		);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void testBackGrowthLimitedToMaximumYears(boolean backFails) throws Exception {
		// vdyp7vdypmodel.for: a start year at or before 1500 becomes 1500, and back growth is limited to 400 years.
		// Age 600 in 2024 with a start age of 0 asks for 1424, so BACK regresses to 2024 - 400 = 1624.
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(20.0)
				.build();
		polygon.getLayers().put("1", layer);
		addStand("PL", 100.0, 600.0, 30.0);
		params.ageStart(0).ageEnd(610).addSelectedExecutionOptionsItem(Parameters.ExecutionOption.BACK_GROW_ENABLED);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		ComponentRunner runner = EasyMock.createNiceMock(ComponentRunner.class);
		var realRunner = new RealComponentRunner();
		runner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runFipStart(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runAdjust(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			realRunner.runAdjust(polygon, ProjectionTypeCode.PRIMARY, EasyMock.getCurrentArgument(2));
			return null;
		});
		runner.runForward(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			state.setProcessingResults(ProjectionStageCode.Forward, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		var backControl = new ArrayList<String>();
		runner.runBack(same(polygon), same(ProjectionTypeCode.PRIMARY), EasyMock.anyObject());
		EasyMock.expectLastCall().andAnswer(() -> {
			PolygonProjectionState state = EasyMock.getCurrentArgument(2);
			backControl.addAll(
					Files.readAllLines(
							state.getExecutionFolder().resolve(ProjectionTypeCode.PRIMARY.toString())
									.resolve(Vdyp7Constants.STAND_BACK_CONTROL_FILE_NAME)
					)
			);
			state.setProcessingResults(
					ProjectionStageCode.Back, ProjectionTypeCode.PRIMARY,
					backFails ? Optional.of(new IOException("back failed")) : Optional.empty()
			);
			return null;
		});
		EasyMock.replay(runner);
		PolygonProjectionRunner.of(polygon, context, runner).project();
		EasyMock.verify(runner);

		assertThat(backControl, hasItem(startsWith("101 1624")));
		var messages = polygon.getMessages().stream()
				.filter(m -> m.getKind() == PolygonMessageKind.CANNOT_PROJECT_BACK_BEYOND_MAX).toList();
		assertThat(messages.size(), is(backFails ? 0 : 1));
		if (!backFails) {
			assertThat(messages.get(0).getSeverity(), is(MessageSeverityCode.WARNING));
			assertThat(
					messages.get(0).getReportMessageText(),
					is("WARN: Unable to Project Stand backward beyond \"400\" years from stand reference age.")
			);
		}
	}

	@ParameterizedTest
	@CsvSource({ "6.1, 1.3, true", "6.0, 1.3, false", "6.1, 1.31, false" })
	void testSecondarySpeciesSuppressionMessage(double leadingHeight, double secondaryHeight, boolean suppressed)
			throws Exception {
		addStand("PL", 60.0, 80.0, 20.0);
		addStand("SX", 40.0, 70.0, 18.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var leading = layer.getSp0sByPercent().get(0);
		var secondary = layer.getSp0sByPercent().get(1);
		leading.getSpeciesGroup().setDominantHeight(leadingHeight);
		secondary.getSpeciesGroup().setDominantHeight(secondaryHeight);
		var sites = new ByteArrayOutputStream();
		try (
				var writer = new VriStartOutputWriter(
						new ByteArrayOutputStream(), new ByteArrayOutputStream(), new ByteArrayOutputStream(), sites
				)
		) {
			writer.writePolygonLayer(layer);
		}
		var messages = polygon.getMessages().stream()
				.filter(m -> m.getKind() == PolygonMessageKind.SECONDARY_SPECIES_SUPRESSED).toList();
		assertThat(messages.size(), is(suppressed ? 1 : 0));
		if (suppressed) {
			var message = messages.get(0);
			assertThat(message.getPolygon(), sameInstance(polygon));
			assertThat(message.getSeverity(), is(MessageSeverityCode.WARNING));
			assertThat(message.getReturnCode(), is(ReturnCode.ERROR_INVALIDSITEINFO));
			assertThat(message.getReportMessageText(), containsString("Secondary species group " + secondary));
			assertThat(message.getReportMessageText(), containsString("w/height 6.1 and age 80 suppressed"));
			assertThat(sites.toString(), containsString("-9.0"));
		}
		assertThat(secondary.getSpeciesGroup().getDominantHeight(), is(secondaryHeight));
	}

	@Test
	void testMissingCrownClosureWithoutSpeciesDisablesProjectionWithMessage() throws Exception {
		layer = new Layer.Builder().layerId("1").polygon(polygon).build();
		polygon.setPrimaryLayer(layer);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.estimateCrownClosure(context);
		assertThat(polygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(false));
		var message = polygon.getMessages().get(0);
		assertThat(message.getKind(), is(PolygonMessageKind.NO_CC));
		assertThat(message.getLayer(), sameInstance(layer));
		assertThat(message.getSeverity(), is(MessageSeverityCode.ERROR));
		assertThat(
				message.getReportMessageText(),
				containsString("Crown Closure was not supplied and there is no leading species")
		);
		assertThat(
				message.getReportMessageText(),
				containsString("ERR: Crown Closure was not supplied and there is no leading species")
		);
	}

	@Test
	void testBuildPolygonProjectionExecutionStructureFailsWhenDirectoryAlreadyExists()
			throws IOException, AbstractProjectionRequestException {

		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		var componentRunner = new RealComponentRunner();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		Files.createDirectory(Path.of(context.getExecutionFolder().toString(), polygon.toString()));

		var ex = assertThrows(PolygonExecutionException.class, unit::buildPolygonProjectionExecutionStructure);
		assertTrue(ex.getMessage().startsWith("Polygon " + polygon.getFeatureId()));
	}

	@Test
	void testCreateFipInputDataFailsWhenExecutionFolderMissing() throws Exception {

		addStand("PL", 78.0, 8.0, 10.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var componentRunner = new RealComponentRunner();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		unit.buildPolygonProjectionExecutionStructure();

		var polygonExecutionFolder = Path.of(context.getExecutionFolder().toString(), polygon.toString());
		try (var paths = Files.walk(polygonExecutionFolder)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.delete(path);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		}

		var ex = assertThrows(PolygonExecutionException.class, unit::performInitialProcessing);
		assertTrue(ex.getMessage().startsWith("Polygon " + polygon.getFeatureId()));
	}

	@Test
	void testTooYoungFIPStartFallthroughVRI() throws AbstractProjectionRequestException, IOException {
		addStand("PL", 100.0, 8.0, 1.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var componentRunner = new RealComponentRunner();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);
		unit.project();
		String progress = new String(context.getProgressLog().getAsStream().readAllBytes());
		context.createYieldTables();
		YieldTable yieldTable = context.getYieldTables().get(0);
		yieldTable.startGeneration();
		yieldTable.endGeneration();

		var content = new String(yieldTable.getAsStream().readAllBytes());
		assertThat(content.length(), is(0));
		assertThat(progress.length(), is(0));
	}

	@Test
	void testTooYoungFIPStartFallthroughVRIWithVeteran() throws AbstractProjectionRequestException, IOException {

		var em = EasyMock.createControl();
		var layer2 = new Layer.Builder().layerId("2").polygon(polygon).doSuppressPerHAYields(false)
				.crownClosure((short) 20).vdyp7LayerCode(ProjectionTypeCode.VETERAN).build();

		Capture<PolygonProjectionState> captureState = EasyMock.newCapture();

		polygon.getLayers().put(layer2.getLayerId(), layer2);

		addStand("PL", 100.0, 8.0, 1.0);
		addStand(layer2, "MB", 100.0, 70.0, 15.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		layer2.setAssignedProjectionType(ProjectionTypeCode.VETERAN);

		polygon.doCompleteDefinition(context);
		ComponentRunner componentRunner = em.mock(ComponentRunner.class);

		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		// Try to run Primary with FIP and fail
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			captureState.getValue().setProcessingResults(
					ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY,
					Optional.of(new ResultBaseAreaLowException(LayerType.PRIMARY, Optional.of(0f), Optional.of(0.5f)))
			);
			return null;
		}).once();

		// Run Primary with VRI
		componentRunner.runVriStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			captureState.getValue()
					.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		}).once();

		// Go straight to VRI for Veteran
		componentRunner.runVriStart(same(polygon), same(ProjectionTypeCode.VETERAN), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			captureState.getValue()
					.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.VETERAN, Optional.empty());
			return null;
		}).once();

		em.replay();

		unit.buildPolygonProjectionExecutionStructure();
		unit.performInitialProcessing();

		em.verify();

	}

	@Test
	void testPrimaryYieldTableWithVeteranWithoutSpecies() throws Exception {
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		try (
				var polygons = getClass().getResourceAsStream("/test-data/veteran-without-species-poly.csv");
				var layers = getClass().getResourceAsStream("/test-data/veteran-without-species-layer.csv")
		) {
			var inputPolygon = new HcsvPolygonStream(context, polygons, layers).getNextPolygon();
			context.startRun();
			PolygonProjectionRunner.of(inputPolygon, context, new RealComponentRunner()).project();
			context.endRun();

			assertThat(inputPolygon.doAllowProjectionOfType(ProjectionTypeCode.PRIMARY), is(true));
			assertThat(inputPolygon.doAllowProjectionOfType(ProjectionTypeCode.VETERAN), is(false));
			var content = new String(context.getYieldTables().get(0).getAsStream().readAllBytes());
			assertThat(content, containsString("4659097"));
		}
	}

	@Test
	void testFipFallthroughVriSkipsVeteranWithoutSpecies() throws Exception {
		var veteran = new Layer.Builder().layerId("2").polygon(polygon).doSuppressPerHAYields(false)
				.assignedProjectionType(ProjectionTypeCode.UNKNOWN).crownClosure((short) 5)
				.vdyp7LayerCode(ProjectionTypeCode.VETERAN).build();
		polygon.getLayers().put(veteran.getLayerId(), veteran);
		polygon.setTargetedVeteranLayer(veteran);
		addStand("PL", 100.0, 8.0, 1.0);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		polygon.doCompleteDefinition(context);

		assertThat(polygon.getVeteranLayer(), nullValue());
		assertThat(polygon.getLayerByProjectionType(ProjectionTypeCode.VETERAN), sameInstance(veteran));
		assertThat(
				polygon.getMessages().stream()
						.filter(message -> message.getKind() == PolygonMessageKind.VETERAN_LAYER_NO_SPECIES).toList(),
				contains(hasProperty("layer", sameInstance(veteran)))
		);

		var em = EasyMock.createControl();
		ComponentRunner componentRunner = em.mock(ComponentRunner.class);
		Capture<PolygonProjectionState> captureState = EasyMock.newCapture();
		componentRunner.runFipStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			captureState.getValue().setProcessingResults(
					ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY,
					Optional.of(new ResultBaseAreaLowException(LayerType.PRIMARY, Optional.of(0f), Optional.of(0.5f)))
			);
			return null;
		});
		componentRunner.runVriStart(same(polygon), same(ProjectionTypeCode.PRIMARY), capture(captureState));
		EasyMock.expectLastCall().andAnswer(() -> {
			captureState.getValue()
					.setProcessingResults(ProjectionStageCode.Initial, ProjectionTypeCode.PRIMARY, Optional.empty());
			return null;
		});
		em.replay();

		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);
		unit.buildPolygonProjectionExecutionStructure();
		unit.performInitialProcessing();

		em.verify();
		assertThat(
				Files.exists(
						captureState.getValue().getExecutionFolder().resolve(ProjectionTypeCode.VETERAN.toString())
								.resolve("virnp01.dat")
				), is(false)
		);
	}

	@Test
	void testValidFIPStart() throws AbstractProjectionRequestException, IOException {
		layer = new Layer.Builder().layerId("1").polygon(polygon).doSuppressPerHAYields(false).crownClosure((short) 20)
				.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).estimatedSiteIndexSpecies("PL").estimatedSiteIndex(5.0)
				.build();
		polygon.getLayers().put(layer.getLayerId(), layer);
		addStand("PL", 100.0, 8.0, 10.0);
		var context = new ProjectionContext(ProjectionRequestKind.HCSV, "TEST", params, false);
		layer.setAssignedProjectionType(ProjectionTypeCode.PRIMARY);
		polygon.doCompleteDefinition(context);
		var componentRunner = new RealComponentRunner();
		var unit = PolygonProjectionRunner.of(polygon, context, componentRunner);

		// Need to start the run in the context before projection to provide yield tables to fill
		context.startRun();
		unit.project();
		context.endRun();
		YieldTable yieldTable = context.getYieldTables().get(0);

		var content = new String(yieldTable.getAsStream().readAllBytes());
		assertThat(content.length(), greaterThan(0));
		assertThat(content, containsString("13919428"));
	}

	/**
	 * Examples of stand exeptions that can be produced by VRIStart
	 */
	static List<Arguments> fipErrors() {
		return List.of(
				Arguments.of(
						new UnsupportedModeException(Optional.empty()), false, ReturnCode.SUCCESS,
						PolygonMessageKind.LOW_SITE, MessageSeverityCode.WARNING
				),
				Arguments.of(
						new UnsupportedModeException(Optional.of(PolygonMode.BATC)), false, ReturnCode.SUCCESS,
						PolygonMessageKind.LOW_SITE, MessageSeverityCode.WARNING
				),

				Arguments.of(
						new TotalAgeLowException(LayerType.PRIMARY, Optional.of(10f), Optional.of(12f)), false,
						ReturnCode.SUCCESS, PolygonMessageKind.BREAST_HEIGHT_AGE_TOO_YOUNG, MessageSeverityCode.WARNING
				),

				Arguments.of(
						new BecMissingException(), true, ReturnCode.SUCCESS,
						PolygonMessageKind.BREAST_HEIGHT_AGE_TOO_YOUNG, MessageSeverityCode.WARNING
				),
				Arguments.of(
						new ResultBaseAreaLowException(LayerType.PRIMARY, Optional.of(10f), Optional.of(12f)), true,
						ReturnCode.SUCCESS, PolygonMessageKind.PREDICATED_BASAL_AREA_TOO_SMALL,
						MessageSeverityCode.WARNING
				),

				Arguments.of(
						new BreastHeightAgeLowException(LayerType.PRIMARY, Optional.of(10f), Optional.of(12f)), false,
						ReturnCode.ERROR_CORELIBRARYERROR, PolygonMessageKind.GENERIC_FIPSTART_ERROR,
						MessageSeverityCode.ERROR
				),
				Arguments.of(
						new CrownClosureLowException(LayerType.PRIMARY, Optional.of(0.5f), Optional.of(0.75f)), false,
						ReturnCode.ERROR_CORELIBRARYERROR, PolygonMessageKind.GENERIC_FIPSTART_ERROR,
						MessageSeverityCode.ERROR
				),
				Arguments.of(
						new HeightLowException(LayerType.PRIMARY, Optional.of(0.5f), Optional.of(0.75f)), false,
						ReturnCode.SUCCESS, PolygonMessageKind.LAYER_HEIGHT_TOO_LOW, MessageSeverityCode.WARNING
				),
				Arguments.of(
						new IncorrectLayerCodesException("X"), false, ReturnCode.ERROR_LAYERNOTPROCESSED,
						PolygonMessageKind.BAD_STAND_DEFINITION, MessageSeverityCode.INFORMATION
				),
				Arguments.of(
						new LayerMissingException(LayerType.PRIMARY), false, ReturnCode.ERROR_CORELIBRARYERROR,
						PolygonMessageKind.GENERIC_FIPSTART_ERROR, MessageSeverityCode.ERROR
				),
				Arguments.of(
						new LayerSpeciesDoNotSumTo100PercentException(LayerType.PRIMARY), false,
						ReturnCode.ERROR_CORELIBRARYERROR, PolygonMessageKind.GENERIC_FIPSTART_ERROR,
						MessageSeverityCode.ERROR
				),
				Arguments.of(
						new SiteIndexLowException(LayerType.PRIMARY, Optional.of(0.5f), Optional.of(0.75f)), false,
						ReturnCode.ERROR_CORELIBRARYERROR, PolygonMessageKind.GENERIC_FIPSTART_ERROR,
						MessageSeverityCode.ERROR
				)
		);
	}

	@ParameterizedTest
	@MethodSource("fipErrors")
	void testHandleFipError(
			StandProcessingException ex, boolean expectedRetryVri, ReturnCode returnCode, PolygonMessageKind kind,
			MessageSeverityCode severity
	) throws AbstractProjectionRequestException, IOException {
		boolean actualRetryVri = PolygonProjectionRunner.handleFipError(polygon, ex, layer);
		var actualMessages = polygon.getMessages();

		assertThat("retry using VRI", actualRetryVri, is(expectedRetryVri));

		assertThat(
				"messages", actualMessages,
				contains(
						allOf(
								hasProperty("layer", sameInstance(layer)), hasProperty("returnCode", is(returnCode)),
								hasProperty("kind", is(kind)), hasProperty("severity", is(severity)),
								hasProperty("stand", nullValue())
						)
				)
		);
	}
}
