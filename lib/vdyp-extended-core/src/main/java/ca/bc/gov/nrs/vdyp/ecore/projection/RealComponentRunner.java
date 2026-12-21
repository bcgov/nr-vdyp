package ca.bc.gov.nrs.vdyp.ecore.projection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.application.VdypApplication;
import ca.bc.gov.nrs.vdyp.application.VdypApplicationIdentifier;
import ca.bc.gov.nrs.vdyp.back.VdypBackApplication;
import ca.bc.gov.nrs.vdyp.back.io.parse.BackControlParser;
import ca.bc.gov.nrs.vdyp.common.VdypApplicationException;
import ca.bc.gov.nrs.vdyp.common.VdypApplicationInitializationException;
import ca.bc.gov.nrs.vdyp.common.VdypApplicationProcessingException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonExecutionException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.OutputFormat;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Vdyp7Constants;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.GrowthModelCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProcessingModeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.NullProjectionResultsReader;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.ProjectionResultsBuilder;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.ProjectionResultsReader;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.RealProjectionResultsReader;
import ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable.YieldTable;
import ca.bc.gov.nrs.vdyp.fip.FipStart;
import ca.bc.gov.nrs.vdyp.forward.VdypForwardApplication;
import ca.bc.gov.nrs.vdyp.io.FileResolver;
import ca.bc.gov.nrs.vdyp.io.FileSystemFileResolver;
import ca.bc.gov.nrs.vdyp.io.parse.common.ResourceParseException;
import ca.bc.gov.nrs.vdyp.io.parse.control.BaseControlParser;
import ca.bc.gov.nrs.vdyp.io.parse.control.ForwardControlParser;
import ca.bc.gov.nrs.vdyp.model.VdypPolygon;
import ca.bc.gov.nrs.vdyp.vri.VriStart;

public class RealComponentRunner implements ComponentRunner {

	private static final Logger logger = LoggerFactory.getLogger(RealComponentRunner.class);

	@FunctionalInterface
	private interface AppRunner<A extends VdypApplication<?>> {
		void accept(A app) throws VdypApplicationInitializationException, VdypApplicationProcessingException;
	}

	/**
	 * Creates a new app instance using the given constructor and runs it with the given runner, handling all exceptions
	 * appropriately.
	 *
	 * @param <A>                The application class
	 * @param polygon            Polygon to process
	 * @param projectionTypeCode Projection type
	 * @param state              Projection state to update
	 * @param appToUse           ID of the app being used
	 * @param getApp             Constructor for the app
	 * @param runApp             Use the app to process the polygon
	 * @throws PolygonExecutionException
	 */
	<A extends VdypApplication<?>> void runApp(
			Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state,
			VdypApplicationIdentifier appToUse, Supplier<A> getApp, AppRunner<A> runApp
	) throws PolygonExecutionException {
		try (A app = getApp.get()) {
			runApp.accept(app);
		} catch (Throwable t) {
			// Do we really want to catch and wrap Errors?
			if (t instanceof VdypApplicationException && t.getCause() != null) {
				state.setProcessingResults(
						ProjectionStageCode.of(appToUse), projectionTypeCode, Optional.of(t.getCause())
				);
				// VdypApplication exceptions are expected to be processed as a result returned from the VdypApplication
				// they came from do not rethrow
			} else {
				state.setProcessingResults(ProjectionStageCode.of(appToUse), projectionTypeCode, Optional.of(t));
				polygon.addMessage(
						builder -> builder.details(
								ReturnCode.ERROR_CORELIBRARYERROR, MessageSeverityCode.ERROR,
								PolygonMessageKind.ERROR_RUNNING_APPLICATION, ProjectionStageCode.of(appToUse),
								"running", t
						)
				);
				throw new PolygonExecutionException(
						polygon.getFeatureId(), "Core Library Error in " + ProjectionStageCode.of(appToUse), t
				);
			}
		}
	}

	/**
	 * Builds the control map for one run of an application, from the shared template control maps (see
	 * {@link TemplateControlMaps#forRun}). Tests override this to avoid parsing real control files.
	 *
	 * @param parser              a new control file parser for the application
	 * @param templateControlFile the application's control file in the execution folder template
	 * @param runControlFiles     control files for this run only, in the run's folder
	 * @param runResolver         resolver for the run's folder
	 * @return the control map for the run
	 */
	Map<String, Object> createControlMap(
			BaseControlParser<?> parser, String templateControlFile, List<String> runControlFiles,
			FileResolver runResolver
	) throws IOException, ResourceParseException {
		return TemplateControlMaps.forRun(parser, templateControlFile, runControlFiles, runResolver);
	}

	/**
	 * Creates a new app instance using the given constructor and runs it, handling all exceptions appropriately. The
	 * app's control map is built from its control file in the execution folder template, whose definitions and
	 * coefficients are parsed once and shared, with the given run control files applied over it. The app's input and
	 * output files are resolved in the projection type's folder. After running it runs the given consumer and passes
	 * the app instance to it.
	 *
	 * @param <A>                 The application class
	 * @param polygon             Polygon to process
	 * @param projectionTypeCode  Projection type
	 * @param state               Projection state to update
	 * @param appToUse            ID of the app being used
	 * @param templateControlFile The app's control file in the execution folder template
	 * @param runControlFiles     Control files written for this run, in the projection type's folder
	 * @param getApp              Constructor for the app
	 * @param after               Actions to perform after running the app
	 * @throws PolygonExecutionException
	 */
	<A extends VdypApplication<?>> void runApp(
			Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state,
			VdypApplicationIdentifier appToUse, String templateControlFile, List<String> runControlFiles,
			Supplier<A> getApp, Consumer<A> after
	) throws PolygonExecutionException {
		ProjectionStageCode stageCode = switch (appToUse) {
		case FIP_START -> ProjectionStageCode.Initial;
		case VDYP_BACK -> ProjectionStageCode.Back;
		case VDYP_FORWARD -> ProjectionStageCode.Forward;
		case VRI_ADJUST -> ProjectionStageCode.Adjust;
		case VRI_START -> ProjectionStageCode.Initial;
		default -> throw new UnsupportedOperationException();
		};
		runApp(polygon, projectionTypeCode, state, appToUse, getApp, app -> {
			var runResolver = new FileSystemFileResolver(
					Path.of(state.getExecutionFolder().toString(), projectionTypeCode.toString()).toAbsolutePath()
			);
			Map<String, Object> controlMap;
			try {
				controlMap = createControlMap(
						app.createControlFileParser(), templateControlFile, runControlFiles, runResolver
				);
			} catch (IOException | ResourceParseException e) {
				throw new VdypApplicationInitializationException(e);
			}
			app.doMain(runResolver, controlMap);
			state.setProcessingResults(stageCode, projectionTypeCode, Optional.empty());
			after.accept(app);
		});
	}

	/**
	 * Mirrors the <code>V7Int_CanProjectProjectionType</code> guard around <code>vdyp7core_runfipmodel</code> in
	 * <code>lcl_PerformFIPModel</code> and around <code>vdyp7core_runvrimodel</code> in
	 * <code>lcl_PerformVRIModel</code>. When projections of the given type have already been disabled (for example
	 * because a site index below {@link Vdyp7Constants#LOW_SITE_INDEX_THRESHOLD} was computed), VDYP7 does not run the
	 * start model. Its run code stays at 0 and the stage is treated as successful, so the yield table is still
	 * generated, without projected yields.
	 *
	 * @return true if the start model must not be run, in which case a successful result has been recorded
	 */
	private static boolean skipInitialProcessingIfProjectionDisabled(
			Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state
	) {
		if (polygon.doAllowProjectionOfType(projectionTypeCode)) {
			return false;
		}

		logger.debug(
				"{}: projections of type {} are disabled; not running the initial processing model", polygon,
				projectionTypeCode
		);
		state.setProcessingResults(ProjectionStageCode.Initial, projectionTypeCode, Optional.empty());
		return true;
	}

	@Override
	public void runFipStart(Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state)
			throws PolygonExecutionException {
		if (skipInitialProcessingIfProjectionDisabled(polygon, projectionTypeCode, state)) {
			return;
		}

		runApp(
				polygon, projectionTypeCode, state, VdypApplicationIdentifier.FIP_START, //
				Vdyp7Constants.FIP_START_CONTROL_FILE_NAME, List.of(), FipStart::new, //
				app -> {
					state.modifyGrowthModel(
							projectionTypeCode, GrowthModelCode.FIP,
							ProcessingModeCode.translatePolygonMode(GrowthModelCode.FIP, app.getModeUsed())
					);
				}
		);
	}

	@Override
	public void runVriStart(Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state)
			throws PolygonExecutionException {
		if (skipInitialProcessingIfProjectionDisabled(polygon, projectionTypeCode, state)) {
			return;
		}

		runApp(
				polygon, projectionTypeCode, state, VdypApplicationIdentifier.VRI_START, //
				Vdyp7Constants.VRI_START_CONTROL_FILE_NAME, List.of(), VriStart::new, //
				app -> {
					state.modifyGrowthModel(
							projectionTypeCode, GrowthModelCode.VRI,
							ProcessingModeCode.translatePolygonMode(GrowthModelCode.VRI, app.getModeUsed())
					);
				}
		);
	}

	@Override
	public void runAdjust(Polygon polygon, ProjectionTypeCode projectionType, PolygonProjectionState state)
			throws PolygonExecutionException {
		if (!polygon.doAllowProjectionOfType(projectionType)) {
			return;
		}
		// ADJUST is currently not being run; we just copy the input to output.

		logger.info("{} {}: ADJUST is operating as a pass-through", polygon, projectionType);

		copyAdjustInputFilesToOutput(polygon, state, projectionType, state.getExecutionFolder());

		state.setProcessingResults(ProjectionStageCode.Adjust, projectionType, Optional.empty());
	}

	private void copyAdjustInputFilesToOutput(
			Polygon polygon, PolygonProjectionState state, ProjectionTypeCode projectionType, Path rootExecutionFolder
	) throws PolygonExecutionException {

		Path executionFolder = Path.of(state.getExecutionFolder().toString(), projectionType.toString());

		try {
			Path polygonInputFile = Path.of(executionFolder.toString(), "vp_01.dat");
			Path polygonOutputFile = Path.of(executionFolder.toString(), "vp_adj.dat");
			Files.copy(polygonInputFile, polygonOutputFile);

			Path speciesInputFile = Path.of(executionFolder.toString(), "vs_01.dat");
			Path speciesOutputFile = Path.of(executionFolder.toString(), "vs_adj.dat");
			Files.copy(speciesInputFile, speciesOutputFile);

			Path utilizationsInputFile = Path.of(executionFolder.toString(), "vu_01.dat");
			Path utilizationsOutputFile = Path.of(executionFolder.toString(), "vu_adj.dat");
			Files.copy(utilizationsInputFile, utilizationsOutputFile);

		} catch (Exception | Error e) {
			throw new PolygonExecutionException(
					polygon.getFeatureId(),
					MessageFormat.format(
							"encountered {0} while running copyAdjustInputFilesToOutput{1}",
							e.getClass().getSimpleName(), e.getMessage() != null ? "; reason: " + e.getMessage() : ""
					), e
			);
		}
	}

	@Override
	public void runForward(Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state)
			throws PolygonExecutionException {
		if (!polygon.doAllowProjectionOfType(projectionTypeCode)) {
			return;
		}

		runApp(
				polygon, projectionTypeCode, state, VdypApplicationIdentifier.VDYP_FORWARD, //
				Vdyp7Constants.FORWARD_CONTROL_FILE_NAME, List.of(Vdyp7Constants.STAND_FORWARD_CONTROL_FILE_NAME),
				VdypForwardApplication::new, app -> {
					// Nothing else to do
				}
		);
	}

	@Override
	public void runBack(Polygon polygon, ProjectionTypeCode projectionTypeCode, PolygonProjectionState state)
			throws PolygonExecutionException {
		if (!polygon.doAllowProjectionOfType(projectionTypeCode)) {
			return;
		}

		runApp(
				polygon, projectionTypeCode, state, VdypApplicationIdentifier.VDYP_BACK, //
				Vdyp7Constants.BACK_CONTROL_FILE_NAME, List.of(Vdyp7Constants.STAND_BACK_CONTROL_FILE_NAME),
				VdypBackApplication::new, app -> {
					// Nothing else to do
				}
		);
	}

	@Override
	public void generateYieldTables(ProjectionContext context, Polygon polygon, PolygonProjectionState state)
			throws YieldTableGenerationException {
		ValidatedParameters params = context.getParams();

		// When CSV or text report output includes both Volume and CFS Biomass, a single combined table is
		// generated by generateYieldTableForPolygon/Layer; skip the separate CFS-only table.
		boolean isCombinedBoth = (params.getOutputFormat() == OutputFormat.CSV_YIELD_TABLE
				|| params.getOutputFormat() == OutputFormat.TEXT_REPORT)
				&& params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES)
				&& params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS);

		// vdyp7console.c line 2376: yield tables are generated only if V7Ext_ProjectStandByAge succeeded, but the
		// Non-Forest Descriptor check that follows is always made.
		var tables = state.isProjectionRangeKnown() ? context.getYieldTables() : List.<YieldTable>of();
		for (YieldTable yieldTable : tables) {
			boolean doGenerateDetailedTableHeader = true;

			if (params.containsOption(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_POLYGON)) {

				var projectionResults = getProjectionResults(polygon, ProjectionTypeCode.PRIMARY, state);

				if (params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES)
						|| params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_BIOMASS)) {

					yieldTable.generateYieldTableForPolygon(
							polygon, projectionResults, state, doGenerateDetailedTableHeader
					);
					doGenerateDetailedTableHeader = false;

					logger.debug("{}: generated polygon-level yield table", polygon);
				}

				if (params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS) && !isCombinedBoth) {
					yieldTable.generateCfsBiomassTableForPolygon(
							polygon, projectionResults, state, doGenerateDetailedTableHeader
					);
					doGenerateDetailedTableHeader = false;

					logger.debug("{}: generated polygon-level CFS biomass table", polygon);
				}

			}

			if (params.containsOption(ExecutionOption.DO_SUMMARIZE_PROJECTION_BY_LAYER)) {

				// order yield tables by supplied layer order to match VDYP7
				var suppliedLayerOrder = Comparator.comparing(LayerReportingInfo::getSourceLayerID);
				var suppliedLayerInfos = polygon.getReportingInfo().getLayerReportingInfos().values().stream()
						.sorted(suppliedLayerOrder).toList();

				for (var layerReportingInfo : suppliedLayerInfos) {

					var layer = layerReportingInfo.getLayer();
					var projectionType = layerReportingInfo.getProcessedAsVDYP7Layer();
					if (!ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST.contains(projectionType)) {
						polygon.addMessage(
								builder -> builder.layer(layer).details(
										ReturnCode.SUCCESS, MessageSeverityCode.INFORMATION,
										PolygonMessageKind.NO_YIELD_TABLE_FOR_UNSELECTED_LAYER, layer.getLayerId()
								)
						);
						continue;
					}

					doGenerateDetailedTableHeader = true;

					var projectionResults = getProjectionResults(polygon, projectionType, state);
					if (params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES)
							|| params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_BIOMASS)) {

						yieldTable.generateYieldTableForPolygonLayer(
								polygon, projectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader
						);
						doGenerateDetailedTableHeader = false;

						logger.debug("{}: generated yield table", layerReportingInfo.getLayer());
					}

					if (params.containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS) && !isCombinedBoth) {
						if (!layerReportingInfo.isDeadStemLayer()) {

							yieldTable.generateCfsBiomassTableForPolygonLayer(
									polygon, projectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader
							);
							doGenerateDetailedTableHeader = false;

							logger.debug("{}: generated CFS biomass table", layer);
						} else {
							polygon.addMessage(
									builder -> builder.layer(layer).details(
											ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
											PolygonMessageKind.NO_YIELD_TABLE_FOR_DEAD_LAYER
									)
							);
						}
					}
				}
			}
		}

		addNonForestDescriptorMessages(polygon, state);
	}

	/**
	 * Adapts the post yield table check in <code>lcl_ProcessCurrentPolygon</code> (vdyp7console.c): if a layer has a
	 * Non-Forest Descriptor and no yield table row with projected information was displayed for it, a warning that the
	 * layer could not be projected is added to the polygon.
	 * <p>
	 * In VDYP7 the "processed as" layer type of a layer is initialised from the layer type supplied in the input and is
	 * replaced by the processing type once the layer has been processed. Therefore, the check applies to layers that
	 * either supplied a VDYP7 layer type or were processed.
	 *
	 * @param polygon the polygon whose yield tables have been generated
	 * @param state   the state of the polygon's projection
	 */
	// package-private for unit testing
	void addNonForestDescriptorMessages(Polygon polygon, PolygonProjectionState state) {

		var reportingInfo = polygon.getReportingInfo();
		if (reportingInfo == null) {
			return;
		}

		var suppliedLayerInfos = reportingInfo.getLayerReportingInfos().values().stream()
				.sorted(Comparator.comparing(LayerReportingInfo::getSourceLayerID)).toList();

		for (var layerReportingInfo : suppliedLayerInfos) {

			var layer = layerReportingInfo.getLayer();
			var firstYearYieldsDisplayed = state.getFirstYearYieldsDisplayed(layer);

			var layerTypeSupplied = layer.getVdyp7LayerCode() != null
					&& layer.getVdyp7LayerCode() != ProjectionTypeCode.UNKNOWN;
			var layerProcessed = ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST
					.contains(layerReportingInfo.getProcessedAsVDYP7Layer());

			var nonForestDescriptor = layer.getNonForestDescriptor();

			if ( (firstYearYieldsDisplayed == null || firstYearYieldsDisplayed <= 0)
					&& (layerTypeSupplied || layerProcessed) && nonForestDescriptor != null
					&& !nonForestDescriptor.isBlank()) {

				polygon.addMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_INCONSISTENT_DATA, MessageSeverityCode.WARNING,
								PolygonMessageKind.LAYER_NON_FOREST_DESC, nonForestDescriptor
						)
				);
			}
		}
	}

	private Map<Integer, VdypPolygon>
			getProjectionResults(Polygon polygon, ProjectionTypeCode projectionType, PolygonProjectionState state)
					throws YieldTableGenerationException {

		Path stepExecutionFolder = Path.of(state.getExecutionFolder().toString(), projectionType.toString())
				.toAbsolutePath();
		var vdypControlFileResolver = new FileSystemFileResolver(stepExecutionFolder);

		try {
			ProjectionResultsReader forwardReader = new NullProjectionResultsReader();

			if (state.didRunProjectionStage(ProjectionStageCode.Forward, projectionType)) {

				Map<String, Object> forwardControlMap = createControlMap(
						new ForwardControlParser(), Vdyp7Constants.FORWARD_CONTROL_FILE_NAME, List.of(),
						vdypControlFileResolver
				);
				forwardReader = new RealProjectionResultsReader(forwardControlMap);
			}

			ProjectionResultsReader backReader = new NullProjectionResultsReader();

			// Only read BACK results when BACK succeeded; a failed BACK must not prevent the FORWARD results from
			// being reported (the failure has already been recorded as a polygon message).
			if (state.didRunProjectionStage(ProjectionStageCode.Back, projectionType)
					&& state.getProcessingResults(ProjectionStageCode.Back, projectionType).isEmpty()) {

				Map<String, Object> backwardsControlMap = createControlMap(
						new BackControlParser(), Vdyp7Constants.BACK_CONTROL_FILE_NAME, List.of(),
						vdypControlFileResolver
				);
				backReader = new RealProjectionResultsReader(backwardsControlMap);
			}

			var projectionResults = ProjectionResultsBuilder
					.read(polygon, state, projectionType, forwardReader, backReader);

			return projectionResults;
		} catch (ResourceParseException | IOException e) {
			throw new YieldTableGenerationException(polygon.getFeatureId(), e);
		}
	}

}
