package ca.bc.gov.nrs.vdyp.ecore.projection;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.application.VdypApplicationIdentifier;
import ca.bc.gov.nrs.vdyp.common.ControlKey;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonExecutionException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonValidationException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.io.write.FipStartOutputWriter;
import ca.bc.gov.nrs.vdyp.ecore.io.write.VdypGrowToYearFileWriter;
import ca.bc.gov.nrs.vdyp.ecore.io.write.VriStartOutputWriter;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ValidationMessage;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ValidationMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.ProjectionParameters;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Vdyp7Constants;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.GrowthModelCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProcessingModeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.utils.Utils;
import ca.bc.gov.nrs.vdyp.exceptions.BaseAreaLowException;
import ca.bc.gov.nrs.vdyp.exceptions.BecMissingException;
import ca.bc.gov.nrs.vdyp.exceptions.FailedToGrowYoungStandException;
import ca.bc.gov.nrs.vdyp.exceptions.HeightLowException;
import ca.bc.gov.nrs.vdyp.exceptions.PreprocessEstimatedBaseAreaLowException;
import ca.bc.gov.nrs.vdyp.exceptions.ProjectMaxBeyondReferenceException;
import ca.bc.gov.nrs.vdyp.exceptions.ResultBaseAreaLowException;
import ca.bc.gov.nrs.vdyp.exceptions.StandProcessingException;
import ca.bc.gov.nrs.vdyp.exceptions.TotalAgeLowException;
import ca.bc.gov.nrs.vdyp.exceptions.UnsupportedModeException;
import ca.bc.gov.nrs.vdyp.io.write.ControlFileWriter;
import ca.bc.gov.nrs.vdyp.model.CommonConstants;
import ca.bc.gov.nrs.vdyp.sindex.Reference;

/**
 * This class is the internal representation of a Polygon to be projected.
 */
public class PolygonProjectionRunner {

	private final static Logger logger = LoggerFactory.getLogger(PolygonProjectionRunner.class);

	private final Polygon polygon;
	private final ProjectionContext context;
	private final ComponentRunner componentRunner;

	private final PolygonProjectionState state;
	private final ProjectionParameters projectionParameters;

	/**
	 * Create a runner for the given {@link Polygon}, in the given {@link ProjectionContext}, using the given
	 * {@link RealComponentRunner}.
	 *
	 * @param polygon         the polygon to project
	 * @param context         the context in which the projection is to occur
	 * @param componentRunner the component runner to use
	 */
	private PolygonProjectionRunner(Polygon polygon, ProjectionContext context, ComponentRunner componentRunner) {

		this.polygon = polygon;
		this.context = context;
		this.componentRunner = componentRunner;

		this.projectionParameters = new ProjectionParameters.Builder() //
				.enableBack(context.getParams().containsOption(ExecutionOption.BACK_GROW_ENABLED)) //
				.enableForward(context.getParams().containsOption(ExecutionOption.FORWARD_GROW_ENABLED)) //
				.measurementYear(polygon.getReferenceYear()).standAgeAtMeasurementYear(0).build();

		this.state = new PolygonProjectionState();
	}

	/**
	 * Create a runner for the given {@link Polygon}, in the given {@link ProjectionContext}, using the given
	 * {@link RealComponentRunner}.
	 *
	 * @param polygon         the polygon to project
	 * @param context         the context in which the projection is to occur
	 * @param componentRunner the component runner to use
	 */
	public static PolygonProjectionRunner
			of(Polygon polygon, ProjectionContext context, ComponentRunner componentRunner) {

		return new PolygonProjectionRunner(polygon, context, componentRunner);
	}

	/**
	 * Run the projection
	 *
	 * @throws PolygonExecutionException     if there's an exception caused by the input data during the projection
	 * @throws PolygonExecutionException     if there's an exception caused by the software during the projection
	 * @throws YieldTableGenerationException if there's an exception during yield table generation
	 */
	void project() throws PolygonExecutionException, YieldTableGenerationException {

		// Begin implementation based on code starting at line 2088 (call to "V7Ext_GetPolygonInfo") in vdyp7console.c.
		// Note the funky error handling in this routine: "rtrnCode" is set to SUCCESS and is potentially set to
		// another value only when YldTable_GeneratePolygonYieldTables is called. "v7RtrnCode" is set to the result
		// of all the other routines and a negative result will sometimes inhibit the execution of a follow-on block
		// of code such as "V7Ext_ProjectStandByAge" and "YldTable_GeneratePolygonYieldTables" but not all. It's hard
		// to understand why things are done the way they are.

		buildPolygonProjectionExecutionStructure();

		performInitialProcessing();

		// VRI ADJUST is not supported at this time, so this code doesn't need to be written:
		// defineAdjustmentSeeds(state);

		determineAgeRange();

		if (state.isProjectionRangeKnown()) {
			performAdjustProcessing();

			performProjection();
		} else {
			// V7Ext_ProjectStandByAge (vdyp7intperform.c) rejects a range whose start age is negative, which is how
			// VDYP7 represents an unknown age. No yield tables are generated in this case either.
			polygon.addMessage(
					builder -> builder.polygon(polygon).details(
							ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.ERROR,
							PolygonMessageKind.POLYGON_AGE_RANGE_UNKNOWN
					)
			);
		}

		generateYieldTablesForPolygon();
	}

	void buildPolygonProjectionExecutionStructure() throws PolygonExecutionException {

		try {
			Path executionFolderPath = Path.of(context.getExecutionFolder().toString(), polygon.toString());
			Path executionFolder = Files.createDirectory(executionFolderPath);

			// Each projection type folder only receives the input, output and per stand control files of its runs.
			// The control and coefficient files of the execution folder template are read once per process, from
			// the class path, by TemplateControlMaps.
			for (ProjectionTypeCode projectionType : ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST) {

				if (polygon.getLayerByProjectionType(projectionType) != null) {
					logger.debug("Creating execution folder for projectionType {}", projectionType);

					Files.createDirectory(executionFolder.resolve(projectionType.toString()));
				}
			}

			state.setExecutionFolder(executionFolder);
		} catch (IOException e) {
			throw new PolygonExecutionException(polygon.getFeatureId(), e);
		}
	}

	/**
	 * <b>V7Ext_PerformInitialProcessing</b>
	 * <p>
	 * Runs the polygon through its initial processing making it capable of being projected to an arbitrary age or year.
	 * <p>
	 * <b>Remarks</b>
	 * <ul>
	 * <li>The polygon is processed through VRISTART or FIPSTART depending on the configuration of the polygon
	 * parameters.
	 * <li>Traps FIPSTART return codes of -4 in addition to -14.
	 * <li>Prevents initial processing if the Projections OK flag has been reset.
	 * </ul>
	 *
	 * @throws PolygonExecutionException to report a range of errors that may be encountered in this step.
	 */
	void performInitialProcessing() throws PolygonExecutionException {

		logger.info("{}: performing initial processing", polygon);

		ProjectionTypeCode primaryProjectionType;
		try {
			primaryProjectionType = this.determineInitialProcessingModel(state);
		} catch (PolygonValidationException e) {
			throw new PolygonExecutionException(e);
		}

		GrowthModelCode initialGrowthModel = state.getGrowthModel(primaryProjectionType);
		ProcessingModeCode initialProcessingMode = state.getProcessingMode(primaryProjectionType);

		for (ProjectionTypeCode projectionType : ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST) {

			if (polygon.getLayerByProjectionType(projectionType) == null) {
				logger.debug(
						"{}: no layers defined for projection type {}; skipping initial processing for this type",
						polygon, projectionType
				);
				continue;
			}

			// Both start models require species; a rejected targeted veteran can still have a projection type.
			if (polygon.getLayerByProjectionType(projectionType).getSp0sAsSupplied().isEmpty()) {
				polygon.disableProjectionsOfType(projectionType);
				continue;
			}

			logger.info(
					"{}: layer exists for projection type {} (processing mode {}); {} processing will occur for this type",
					polygon, projectionType, initialProcessingMode, initialGrowthModel
			);

			switch (initialGrowthModel) {
			case FIP: {

				var doRetryUsingVriStart = false;

				createFipInputData(projectionType, initialProcessingMode, state);

				componentRunner.runFipStart(polygon, projectionType, state);

				var oFipResult = state.getProcessingResults(ProjectionStageCode.Initial, projectionType);

				if (oFipResult.isEmpty()) {
					logger.debug(
							"{}: performed FIP Model successfully for projection type {}", polygon, projectionType
					);
				} else {
					var fipResult = oFipResult.get();

					logger.debug(
							"{}: FIP Model failed for projection type {}{}", polygon, projectionType,
							fipResult.getMessage() != null ? ": " + fipResult.getMessage() : ""
					);

					if (fipResult instanceof StandProcessingException spe) {

						var layer = polygon.getLayerByProjectionType(projectionType);
						doRetryUsingVriStart = FipStartProcessingResult.doRetryUsingVriStart(spe);

						doRetryUsingVriStart |= handleFipError(polygon, spe, layer);

						// If a layer fails in FIP in a way that causes it to fail over to VRI, subsequent layers
						// should
						// go straight to VRI
						// This is a bit odd but it's what VDYP 7 does. See VDYP-1052
						initialGrowthModel = GrowthModelCode.VRI;
						initialProcessingMode = ProcessingModeCode.VRI_VriYoung;
					} else {
						polygon.addMessage(
								builder -> builder.details(
										ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
										PolygonMessageKind.BAD_STAND_DEFINITION
								)
						);
					}
				}
				if (doRetryUsingVriStart) {
					logger.debug("{}: falling through to VRI Model", polygon);
					state.modifyAllProjectionTypeGrowthModels(GrowthModelCode.VRI, ProcessingModeCode.VRI_VriYoung);
					// VRI and FIP share a projectionStageCode
					state.resetProcessingResults(ProjectionStageCode.Initial, projectionType);
				} else {
					if (oFipResult.isPresent()) {
						polygon.disableProjectionsOfType(projectionType);
						polygon.addMessage(
								builder -> builder.details(
										ReturnCode.ERROR_CORELIBRARYERROR, MessageSeverityCode.ERROR,
										PolygonMessageKind.ERROR_RUNNING_APPLICATION,
										VdypApplicationIdentifier.FIP_START, "running", oFipResult.get()
								)
						);
						throw new PolygonExecutionException(polygon.getFeatureId(), oFipResult.get());
					}
					break;
				}
			}

			case VRI: {
				createVriInputData(projectionType, state);

				componentRunner.runVriStart(polygon, projectionType, state);

				var oVriResult = state.getProcessingResults(ProjectionStageCode.Initial, projectionType);
				if (oVriResult.isEmpty()) {
					logger.debug(
							"{}: performed VRI Model successfully for projection type {}", polygon, projectionType
					);

					// There is a function in VDYP7 that accesses the results from the start application to extract what
					// mode was used and sets for use by all future projection types. That is reflected here The
					// RealCompomentRunner is setting this value in the state (See vdyp7core_getfipvriprocessinginfo
					// vdyp7intperform.c ~1500 NOTE: the other values read out are set in the state already on a per
					// projection type basis
					initialGrowthModel = state.getGrowthModel(projectionType);
					initialProcessingMode = state.getProcessingMode(projectionType);
					state.modifyAllProjectionTypeGrowthModels(initialGrowthModel, initialProcessingMode);
				} else {

					var vriResult = oVriResult.get();

					logger.debug(
							"{}: VRI Model failed for projection type {}{}", polygon, projectionType,
							vriResult.getMessage() != null ? ": " + vriResult.getMessage() : ""
					);

					polygon.disableProjectionsOfType(projectionType);

					if (vriResult instanceof StandProcessingException spe) {

						var errorNumber = spe.getIpassCode(VdypApplicationIdentifier.VRI_START);
						int errorNumberVal = errorNumber.orElse(0);

						var layer = polygon.getLayerByProjectionType(projectionType);

						// three unique exceptions use the same ipass code of -7 this captures all clearly
						if (errorNumberVal == -7) {
							polygon.addMessage(
									builder -> builder.layer(layer).details(
											ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
											PolygonMessageKind.LAYER_DETAILS_MISSING
									)
							);
						} else if (vriResult instanceof PreprocessEstimatedBaseAreaLowException) {
							polygon.addMessage(
									builder -> builder.layer(layer).details(
											ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
											PolygonMessageKind.PREDICATED_BASAL_AREA_TOO_SMALL, "VRISTART",
											vriResult.getMessage() + " [" + errorNumberVal + "]"
									)
							);
						} else if (vriResult instanceof FailedToGrowYoungStandException) {
							polygon.addMessage(
									builder -> builder.layer(layer).details(
											ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
											PolygonMessageKind.NO_VIABLE_STAND_DESCRIPTION, "VRISTART",
											vriResult.getMessage() + " [" + errorNumberVal + "]"
									)
							);
						} else {
							polygon.addMessage(
									builder -> builder.layer(layer).details(
											ReturnCode.ERROR_CORELIBRARYERROR, MessageSeverityCode.ERROR,
											PolygonMessageKind.GENERIC_VRISTART_ERROR,
											vriResult.getMessage() + " [" + errorNumberVal + "]"
									)
							);
						}
					} else {
						polygon.addMessage(
								builder -> builder.details(
										ReturnCode.ERROR_CORELIBRARYERROR, MessageSeverityCode.ERROR,
										PolygonMessageKind.ERROR_RUNNING_APPLICATION,
										VdypApplicationIdentifier.VRI_START, "running", oVriResult.get()
								)
						);
					}
				}
				break;
			}
			default: {
				var currentGrowthModel = state.getGrowthModel(projectionType);

				polygon.addMessage(
						builder -> builder.details(
								ReturnCode.ERROR_INTERNALERROR, MessageSeverityCode.FATAL_ERROR,
								PolygonMessageKind.UNRECOGNIZED_GROWTH_MODEL, currentGrowthModel
						)
				);
			}
			}

		}

	}

	static boolean handleFipError(Polygon polygon, StandProcessingException spe, Layer layer) {
		Optional<Integer> errorCodeO = spe.getIpassCode(VdypApplicationIdentifier.FIP_START);
		int errorCode = errorCodeO.orElse(0);
		if (errorCode == -2) {
			// Two exceptions results in this message
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
							PolygonMessageKind.BAD_STAND_DEFINITION
					)
			);
			return false;
		}

		if (spe instanceof UnsupportedModeException) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.SUCCESS, MessageSeverityCode.WARNING, PolygonMessageKind.LOW_SITE,
							spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return false;
		}

		if (spe instanceof TotalAgeLowException) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
							PolygonMessageKind.BREAST_HEIGHT_AGE_TOO_YOUNG, "FipStart",
							spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return false;
		}

		if (spe instanceof HeightLowException) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.SUCCESS, MessageSeverityCode.WARNING, PolygonMessageKind.LAYER_HEIGHT_TOO_LOW,
							"FIPSTART", spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return false;
		}

		if (spe instanceof BecMissingException) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
							PolygonMessageKind.BREAST_HEIGHT_AGE_TOO_YOUNG, "FIPSTART",
							spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return true;
		}

		if (spe instanceof ResultBaseAreaLowException || spe instanceof BaseAreaLowException) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
							PolygonMessageKind.PREDICATED_BASAL_AREA_TOO_SMALL, "FIPSTART",
							spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return true;
		}

		{
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.ERROR_CORELIBRARYERROR, MessageSeverityCode.ERROR,
							PolygonMessageKind.GENERIC_FIPSTART_ERROR, spe.getMessage() + " [" + errorCode + "]"
					)
			);
			return false;
		}
	}

	/**
	 * <b>V7Ext_InitialProcessingModeToBeUsed</b>
	 * <p>
	 * Determines the processing mode which to the stand will be initially subjected. The results are stored in the
	 * supplied <code>state</code> object.
	 * <p>
	 * <b>Remarks</b>
	 * <ul>
	 * <li>The processing mode is specified according to how the stand is defined. The mode is completely defined by the
	 * stand attributes and is not explicitly chosen by the caller.
	 * <li>The focus of the decision is the species group (sp0).
	 * <li>Changed FIPSTART decision logic to look at Non-Productive status.
	 * <li>Expanded the list of possible FIP non-productive codes to be any value rather than a subset.
	 * <li>Handle sitution where polygon consists solely of a dead layer. Prior to this, if only a dead layer, then the
	 * primary layer could not be found and an error is returned. Determine the processing model to which the stand will
	 * be initially subject.
	 * </ul>
	 *
	 * @param state the initial state of the projection of the polygon to this point.
	 * @return the projection type code
	 * @throws PolygonValidationException if the polygon definition contains errors
	 */
	private ProjectionTypeCode determineInitialProcessingModel(PolygonProjectionState state)
			throws PolygonValidationException {

		var rGrowthModel = new Reference<GrowthModelCode>();
		var rProcessingMode = new Reference<ProcessingModeCode>();
		var rPrimaryLayer = new Reference<Layer>();
		var rProjectionType = new Reference<ProjectionTypeCode>();

		polygon.calculateInitialProcessingModel(rGrowthModel, rProcessingMode, rPrimaryLayer, rProjectionType);

		Validate.isTrue(
				rGrowthModel.isPresent() && rProcessingMode.isPresent(),
				"PolygonProjectionRunner.determineInitialProcessingModel: at least one of rGrowthModel and rProcessingMode is not present"
		);

		if (!rPrimaryLayer.isPresent()) {
			throw new PolygonValidationException(
					new ValidationMessage(ValidationMessageKind.PRIMARY_LAYER_NOT_FOUND, polygon)
			);
		}

		var primaryLayer = rPrimaryLayer.get();
		var projectionType = rProjectionType.get();

		// Check if the stand is non-productive.
		if (polygon.getNonProductiveDescriptor() != null) {
			if (!primaryLayer.getSp0sAsSupplied().isEmpty()) {
				logger.debug(
						"{}: stand labelled with Non-Productive Code {}, but also contains a stand description.",
						polygon, polygon.getNonProductiveDescriptor()
				);
			} else {
				polygon.disableProjectionsOfType(primaryLayer.getAssignedProjectionType());

				polygon.addMessage(
						builder -> builder.layer(primaryLayer).details(
								ReturnCode.ERROR_POLYGONNONPRODUCTIVE, MessageSeverityCode.ERROR,
								PolygonMessageKind.LAYER_NOT_COMPLETELY_DEFINED
						)
				);
			}
		}

		if (primaryLayer.getNonForestDescriptor() != null) {
			if (!primaryLayer.getSp0sAsSupplied().isEmpty()) {
				logger.debug(
						"{}: stand labelled with Non-Productive Code {}, but also contains a stand description.",
						polygon, polygon.getNonProductiveDescriptor()
				);
			} else {
				polygon.disableProjectionsOfType(primaryLayer.getAssignedProjectionType());

				polygon.addMessage(
						builder -> builder.layer(primaryLayer).details(
								ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
								PolygonMessageKind.LAYER_NON_FOREST_DESC, primaryLayer.getNonForestDescriptor()
						)
				);
			}
		}

		Stand leadingSp0 = primaryLayer.determineLeadingSp0(0 /* leading */);
		if (leadingSp0 == null) {
			polygon.disableProjectionsOfType(primaryLayer.getAssignedProjectionType());

			polygon.addMessage(
					builder -> builder.layer(primaryLayer).details(
							ReturnCode.ERROR_SPECIESNOTFOUND, MessageSeverityCode.ERROR,
							PolygonMessageKind.NO_LEADING_SPECIES
					)
			);
		} else {
			logger.debug(
					"{} - {}: primary layer determined to be {} (percentage {})", polygon, projectionType, primaryLayer,
					leadingSp0.getSpeciesGroup().getSpeciesPercent()
			);
		}

		state.setGrowthModel(projectionType, rGrowthModel.get(), rProcessingMode.get());
		logger.trace(
				"Polygon {}: growth model {}; processing mode {}", this, rGrowthModel.get(), rProcessingMode.get()
		);

		return projectionType;
	}

	private void createFipInputData(
			ProjectionTypeCode projectionType, ProcessingModeCode processingMode, PolygonProjectionState state
	) throws PolygonExecutionException {

		Path stepExecutionFolder = Path.of(state.getExecutionFolder().toString(), projectionType.toString());

		FileOutputStream polygonOutputStream = null;
		FileOutputStream layersOutputStream = null;
		FileOutputStream speciesOutputStream = null;
		try {
			Path polygonFile = Path.of(stepExecutionFolder.toString(), "fip_p01.dat");
			polygonOutputStream = new FileOutputStream(polygonFile.toFile());

			Path layersFile = Path.of(stepExecutionFolder.toString(), "fip_l01.dat");
			layersOutputStream = new FileOutputStream(layersFile.toFile());

			Path speciesFile = Path.of(stepExecutionFolder.toString(), "fip_ls01.dat");
			speciesOutputStream = new FileOutputStream(speciesFile.toFile());

			try (
					var outputWriter = new FipStartOutputWriter(
							polygonOutputStream, layersOutputStream, speciesOutputStream
					)
			) {
				outputWriter.writePolygon(polygon, projectionType, processingMode, state);
				outputWriter.writePolygonLayer(polygon.getLayerByProjectionType(projectionType));
			}
		} catch (Exception e) {
			throw new PolygonExecutionException(
					polygon.getFeatureId(),
					MessageFormat.format(
							"encountered {0} while running creating FIP input data{1}", e.getClass().getName(),
							e.getMessage() != null ? "; reason: " + e.getMessage() : ""
					)
			);
		} finally {
			Utils.close(speciesOutputStream, "PolygonProjectionRunner.speciesOutputStream");
			Utils.close(layersOutputStream, "PolygonProjectionRunner.layersOutputStream");
			Utils.close(polygonOutputStream, "PolygonProjectionRunner.polygonOutputStream");
		}
	}

	private void createVriInputData(ProjectionTypeCode projectionTypeCode, PolygonProjectionState state)
			throws PolygonExecutionException {

		Path stepExecutionFolder = Path.of(state.getExecutionFolder().toString(), projectionTypeCode.toString());

		FileOutputStream polygonOutputStream = null;
		FileOutputStream layersOutputStream = null;
		FileOutputStream speciesOutputStream = null;
		FileOutputStream siteIndexOutputStream = null;

		try {
			Path polygonFile = Path.of(stepExecutionFolder.toString(), "virnp01.dat");
			polygonOutputStream = new FileOutputStream(polygonFile.toFile());

			Path layersFile = Path.of(stepExecutionFolder.toString(), "vrinl01.dat");
			layersOutputStream = new FileOutputStream(layersFile.toFile());

			Path speciesFile = Path.of(stepExecutionFolder.toString(), "vrinsp01.dat");
			speciesOutputStream = new FileOutputStream(speciesFile.toFile());

			Path siteIndexFile = Path.of(stepExecutionFolder.toString(), "vrinsi01.dat");
			siteIndexOutputStream = new FileOutputStream(siteIndexFile.toFile());

			try (
					var outputWriter = new VriStartOutputWriter(
							polygonOutputStream, layersOutputStream, speciesOutputStream, siteIndexOutputStream
					)
			) {
				outputWriter.writePolygon(polygon, projectionTypeCode, state);
				outputWriter.writePolygonLayer(polygon.getLayerByProjectionType(projectionTypeCode));
			}
		} catch (Exception e) {
			throw new PolygonExecutionException(
					polygon.getFeatureId(),
					MessageFormat.format(
							"encountered {0} while running creating VRI input data{1}", e.getClass().getName(),
							e.getMessage() != null ? "; reason: " + e.getMessage() : ""
					), e
			);
		} finally {
			Utils.close(siteIndexOutputStream, "PolygonProjectionRunner.siteIndexOutputStream");
			Utils.close(speciesOutputStream, "PolygonProjectionRunner.speciesOutputStream");
			Utils.close(layersOutputStream, "PolygonProjectionRunner.layersOutputStream");
			Utils.close(polygonOutputStream, "PolygonProjectionRunner.polygonOutputStream");
		}
	}

	private void performAdjustProcessing() throws PolygonExecutionException {

		logger.info("{}: performing ADJUST", polygon);

		for (ProjectionTypeCode projectionType : ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST) {

			if (polygon.getLayerByProjectionType(projectionType) == null) {
				continue;
			}

			logger.debug(
					"{}: layer exists for projection type {} (growth model {}; processing mode {}); ADJUST will occur for this type",
					polygon, projectionType, state.getGrowthModel(projectionType),
					state.getProcessingMode(projectionType)
			);

			componentRunner.runAdjust(polygon, projectionType, state);
		}
	}

	private void performProjection() throws PolygonExecutionException {

		logger.info("{}: performing FORWARD/BACK", polygon);

		if (polygon.getReferenceYear() == null) {
			throw new IllegalStateException(MessageFormat.format("{0}: reference year is null", polygon));
		}

		var measurementYear = polygon.getReferenceYear().intValue();

		for (ProjectionTypeCode projectionType : ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST) {

			if (!polygon.doAllowProjectionOfType(projectionType)) {
				logger.warn("{}: projections of type {} for this polygon are not allowed", polygon, projectionType);

				continue;
			}

			var layer = polygon.getLayerByProjectionType(projectionType);
			if (layer == null) {
				// There is no layer for this projection type; go to next projection type.
				continue;
			}

			logger.debug(
					"{}: layer exists for projection type {} (growth model {}; processing mode {}); unless disabled, projection will occur for this type",
					polygon, projectionType, state.getGrowthModel(projectionType),
					state.getProcessingMode(projectionType)
			);

			Double primaryLayerAge = null;

			if (polygon.getPrimaryLayer() != null) {
				primaryLayerAge = polygon.getPrimaryLayer().determineLayerAgeAtYear(polygon.getReferenceYear());
			}

			switch (projectionType) {
			case PRIMARY:
				// do nothing - state contains the correct start and end ages already.
				break;
			case DEAD: {
				if (layer.getAgeAtDeath() != null) {
					state.updateProjectionRange(projectionType, layer.getAgeAtDeath(), layer.getAgeAtDeath());
				} else {
					var startAge = layer.determineLayerAgeAtYear(polygon.getReferenceYear());
					state.updateProjectionRange(projectionType, startAge, startAge);
				}
				break;
			}
			default: {
				if (polygon.getPrimaryLayer() == null) {
					throw new PolygonExecutionException(
							polygon.getFeatureId(),
							MessageFormat.format(
									"unable to project layer {0} since the age of the polygon''s primary layer can''t"
											+ " be calculated at year {1}. Reason: the polygon has no primary layer",
									layer, polygon.getReferenceYear()
							)
					);
				}

				if (primaryLayerAge == null) {
					// V7Ext_ProjectStandByAge (vdyp7intperform.c): V7Ext_DetermineLayerAgeAtYear returns a negative
					// error code in place of an unknown age, and VDYP7 uses that code as the age of the primary layer.
					// The other layers are therefore still projected, over a range that is later by that amount.
					primaryLayerAge = (double) (polygon.getPrimaryLayer().determineLeadingSp0(0) == null
							? ReturnCode.ERROR_SPECIESNOTFOUND : ReturnCode.ERROR_INVALIDSITEINFO).errorCode;
				}

				var referenceAge = layer.determineLayerAgeAtYear(polygon.getReferenceYear());
				var startAge = state.getStartAge(projectionType) + referenceAge - primaryLayerAge;
				var endAge = state.getEndAge(projectionType) + referenceAge - primaryLayerAge;
				state.updateProjectionRange(projectionType, startAge, endAge);
				break;
			}
			}

			// Determine the stand age, based on the leading site Sp0.
			var leadingSp0 = layer.determineLeadingSp0(0);
			if (leadingSp0 == null) {
				throw new PolygonExecutionException(
						polygon.getFeatureId(),
						MessageFormat.format(
								"unable to project since layer {0} has no leading Sp0 at year {1}", layer,
								polygon.getReferenceYear()
						)
				);
			}

			var doAllowForward = projectionParameters.isForwardEnabled();
			var doAllowBack = projectionParameters.isBackEnabled();
			if (state.getGrowthModel(projectionType) == GrowthModelCode.VRI
					&& state.getProcessingMode(projectionType) == ProcessingModeCode.VRI_VriYoung) {
				doAllowBack = false;
			}

			// Determine the range of years over which the projection(s) are to occur.

			var standAge = leadingSp0.getSpeciesGroup().getTotalAge();

			// The requested years are kept for messages, as VDYP7 reports those.
			int requestedStartYear = adjustMeasurementYearAsNecessary(
					measurementYear, state.getStartAge(projectionType), standAge
			);
			int requestedEndYear = adjustMeasurementYearAsNecessary(
					measurementYear, state.getEndAge(projectionType), standAge
			);

			var limitedYears = limitProjectionYears(requestedStartYear, requestedEndYear);
			int startYear = limitedYears.startYear();
			int endYear = limitedYears.endYear();

			// If the year range includes measurement year use Forward to get the results Forward VDYP7 had a bunch of
			// logic in storing and loading results, but by and large this will result in simply always using Forward
			// results for Reference Year which involves no actual grow work anyway
			// vdyp7vdypmodel.for lines 226 - 233: years at or before 1500 are treated as 1500, and the range is
			// ordered. The original years are kept for messages, as VDYP7 reports those.
			int backStartYear = Math.max(startYear, Vdyp7Constants.MIN_PROJECTION_YEAR);
			int backEndYear = Math.max(endYear, Vdyp7Constants.MIN_PROJECTION_YEAR);
			if (backStartYear > backEndYear) {
				backStartYear = backEndYear;
			}

			int yearsToGrowForward = Math.max(endYear - measurementYear, -1);
			int yearsToGrowBack = Math.max(measurementYear - backStartYear, 0);

			// vdyp7vdypmodel.for lines 270 - 274: back growth is limited to maximumYearsToBackGrow
			boolean truncateBackwardProjection = false;
			if (yearsToGrowBack > Vdyp7Constants.MAX_YEARS_TO_BACK_GROW) {
				yearsToGrowBack = Vdyp7Constants.MAX_YEARS_TO_BACK_GROW;
				truncateBackwardProjection = true;
			}

			if (yearsToGrowBack == 0 && yearsToGrowForward <= 0) {
				// vdyp7vdypmodel.for lines 278 - 282
				doAllowForward = true;
				yearsToGrowForward = 1;
			}

			// vdyp7vdypmodel.for lines 276 - 280: forward growth is limited to maximumYearsToGrow. VDYP7 applies this
			// before the check above, which cannot change the outcome as that check needs no forward growth.
			boolean truncateForwardProjection = false;
			if (yearsToGrowForward > Vdyp7Constants.MAX_YEARS_TO_GROW) {
				yearsToGrowForward = Vdyp7Constants.MAX_YEARS_TO_GROW;
				truncateForwardProjection = true;
			}

			int projectionStartYear = measurementYear - yearsToGrowBack;
			int firstRequestedYear = startYear;

			context.recordProjectionDetails(polygon, projectionType, projectionStartYear, firstRequestedYear);

			Path executionFolder = Path.of(state.getExecutionFolder().toString(), projectionType.toString());

			if (doAllowForward) {
				if (yearsToGrowForward >= 0) {

					// TODO: there is logic in VDYP7Console that will try the projection a second time
					// if the first try failed AND adjustments were supplied that time - the second time,
					// no adjustments are supplied. Since we aren't using ADJUST at this time, there's no
					// need to implement this logic.

					generateYearToGrowFile(executionFolder, measurementYear, yearsToGrowForward);

					generateStandControlFile(executionFolder);

					componentRunner.runForward(polygon, projectionType, state);

					handleProjection(
							ProjectionStageCode.Forward, projectionType, layer, requestedStartYear, requestedEndYear,
							ex -> {
								if (ex instanceof ProjectMaxBeyondReferenceException) {
									polygon.addMessage(
											builder -> builder.layer(layer).details(
													ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
													PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX,
													CommonConstants.MAX_YEARS_BEYOND_REFERENCE_AGE
											)
									);
									return true;
								}
								return false;
							}
					);

					// vdyp7vdypmodel.for lines 420 - 422; reported by vdyp7intperform.c
					if (truncateForwardProjection
							&& state.getProcessingResults(ProjectionStageCode.Forward, projectionType).isEmpty()) {
						polygon.addMessage(
								builder -> builder.layer(layer).details(
										ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
										PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX, Vdyp7Constants.MAX_YEARS_TO_GROW
								)
						);
					}

					logger.debug(
							"{}: performed Forward; result: {}", layer,
							state.getProcessingResults(ProjectionStageCode.Forward, projectionType)
									.map(e -> e.getMessage() != null ? e.getMessage() : e.getClass().getName())
									.orElse("success")
					);
				} else {
					logger.info("{}: forward projection skipped because yearsToGrowForward is less than 0", layer);
				}
			} else {
				logger.info("{}: forward projection required but disabled", layer);
			}

			if (doAllowBack) {
				if (yearsToGrowBack > 0) {

					// BACK reads the backwards growth target value from entry 101 in the
					// control file. Supply it in a per-stand control file.
					generateBackStandControlFile(polygon.getFeatureId(), executionFolder, projectionStartYear);

					componentRunner.runBack(polygon, projectionType, state);

					handleProjection(
							ProjectionStageCode.Back, projectionType, layer, requestedStartYear, requestedEndYear
					);

					// vdyp7loaddataresults.for lines 359 - 362 and vdyp7intperform.c lines 7935 - 7944
					if (truncateBackwardProjection
							&& state.getProcessingResults(ProjectionStageCode.Back, projectionType).isEmpty()) {
						polygon.addMessage(
								builder -> builder.layer(layer).details(
										ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
										PolygonMessageKind.CANNOT_PROJECT_BACK_BEYOND_MAX,
										Vdyp7Constants.MAX_YEARS_TO_BACK_GROW
								)
						);
					}

					logger.debug(
							"{}: performed Back; result: {}", layer,
							state.getProcessingResults(ProjectionStageCode.Back, projectionType)
									.map(e -> e.getMessage() != null ? e.getMessage() : e.getClass().getName())
									.orElse("success")
					);
				} else {
					logger.info("{}: backwards projection skipped because yearsToGrowBack is 0", layer);
				}
			} else {
				logger.info("{}: backwards projection required but disabled", layer);
			}
		}
	}

	@SafeVarargs
	final protected void handleProjection(
			ProjectionStageCode stage, ProjectionTypeCode projectionType, Layer layer, int startYear, int endYear,
			Predicate<Throwable>... handlers
	) {
		var result = state.getProcessingResults(stage, projectionType);
		if (result.isPresent()) {
			// In the event something happens in processing continue with projection
			logger.error(
					"{}: {} projection of type {} resulted in a message {}", polygon, stage, projectionType,
					result.get().getMessage() != null ? ": " + result.get().getMessage() : ""
			);
			Throwable processingException = result.get();
			for (var handler : handlers) {
				// If one of the handlers succeeds, stop
				if (handler.test(processingException))
					return;
			}

			// Default handler if none could handle it

			var messageKind = switch (stage) {
			case Forward -> PolygonMessageKind.ERROR_PROJECTING_FORWARD;
			case Back -> PolygonMessageKind.ERROR_PROJECTING_BACK;
			default -> throw new IllegalStateException(
					"handleProjection should only be called with a projection stage not " + stage
			);
			};
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.ERROR_INTERNALERROR, MessageSeverityCode.ERROR, messageKind,
							processingException.getMessage(), startYear, endYear
					)
			);

		}
	}

	/**
	 * vdyp7console.c lines 2168 - 2346
	 * <p>
	 * Determine the range of ages over which the polygon is to be projected. When the stand age is not known and a year
	 * is forced into the yield table, VDYP7 replaces the start age with the (negative) error code it received in place
	 * of the age. Here, the start age becomes null, see {@link PolygonProjectionState#isProjectionRangeKnown()}.
	 */
	private void determineAgeRange() {

		Integer measurementYear = polygon.getMeasurementYear();
		Double standAgeAtMeasurementYear = polygon.determineStandAgeAtYear(measurementYear);
		if (standAgeAtMeasurementYear != null) {
			standAgeAtMeasurementYear = Double.valueOf(Math.round(standAgeAtMeasurementYear));
		}

		logger.debug(
				"{}: determined age is {} at measurement year {}", polygon, standAgeAtMeasurementYear, measurementYear
		);

		// Determine the year range of the projection.

		Double startAge = calculateStartAge();

		Double endAge = calculateEndAge();

		// We need to make an allowance for the reference year and the current year. We need to
		// check if they extend the range of years to be projected.

		if (context.getParams().getSelectedExecutionOptions()
				.contains(ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES)) {

			if (startAge == null || standAgeAtMeasurementYear == null || standAgeAtMeasurementYear < startAge) {
				startAge = standAgeAtMeasurementYear;
			}

			if (endAge == null || standAgeAtMeasurementYear == null || standAgeAtMeasurementYear > endAge) {
				endAge = standAgeAtMeasurementYear;
			}

			logger.debug("{}: start and end age after considering reference year: {}, {}", polygon, startAge, endAge);
		}

		if (context.getParams().getSelectedExecutionOptions()
				.contains(ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES)) {

			Double standAgeAtCurrentYear = polygon.determineStandAgeAtYear(LocalDate.now(ZoneOffset.UTC).getYear());
			if (startAge == null || standAgeAtCurrentYear == null || standAgeAtCurrentYear < startAge) {
				startAge = standAgeAtCurrentYear;
			}

			if (endAge == null || standAgeAtCurrentYear == null || standAgeAtCurrentYear > endAge) {
				endAge = standAgeAtCurrentYear;
			}

			logger.debug("{}: start and end age after considering current year: {}, {}", polygon, startAge, endAge);
		}

		if (context.getParams().getYearForcedIntoYieldTable() != null) {

			Double standAgeAtGivenYear = polygon
					.determineStandAgeAtYear(context.getParams().getYearForcedIntoYieldTable());
			if (startAge == null || standAgeAtGivenYear == null || standAgeAtGivenYear < startAge) {
				startAge = standAgeAtGivenYear;
			}

			if (endAge == null || standAgeAtGivenYear == null || standAgeAtGivenYear > endAge) {
				endAge = standAgeAtGivenYear;
			}

			logger.debug("{}: start and end age after considering special year: {}, {}", polygon, startAge, endAge);
		}

		state.setProjectionRange(startAge, endAge);
	}

	/**
	 * Calculate the starting age over which the yield table is to be produced.
	 * <p>
	 * This will be the minimum of the supplied AgeStart value and the age of the layer at the given YearStart, if both
	 * are supplied. If only the latter has a value, it is used. Otherwise, AgeStart is used (even if null.)
	 *
	 * @return as described
	 */
	private Double calculateStartAge() {

		Double calculatedAge = null;

		Double ageAtYear = null;
		if (context.getParams().getYearStart() != null) {
			ageAtYear = polygon.determineStandAgeAtYear(context.getParams().getYearStart());
		}

		Integer suppliedAgeStart = context.getParams().getAgeStart();
		if (ageAtYear != null && suppliedAgeStart != null) {
			calculatedAge = Math.min(ageAtYear, suppliedAgeStart);
		} else if (ageAtYear != null) {
			calculatedAge = ageAtYear;
		} else if (suppliedAgeStart != null) {
			calculatedAge = Double.valueOf(suppliedAgeStart);
		}

		logger.debug("{}: starting age of yield table has been determined to be {}", polygon, calculatedAge);

		return calculatedAge;
	}

	/**
	 * Calculate the ending age over which the yield table is to be produced.
	 * <p>
	 * This will be the minimum of the supplied AgeEnd value and the age of the layer at the given YearEnd, if both are
	 * supplied. If only the latter has a value, it is used. Otherwise, AgeEnd is used (even if null.)
	 *
	 * @return as described
	 */
	private Double calculateEndAge() {

		Double calculatedAge = null;

		Double ageAtYearEnd = null;
		if (context.getParams().getYearEnd() != null) {
			ageAtYearEnd = polygon.determineStandAgeAtYear(context.getParams().getYearEnd());
		}

		Integer suppliedAgeEnd = context.getParams().getAgeEnd();
		if (ageAtYearEnd != null && suppliedAgeEnd != null) {
			// Yes, min. The reason is that since ONLY AgeYearRangeCombinationKind.INTERSECT
			// is supported, there's no need to project past the minimum of the two values.
			calculatedAge = Math.min(ageAtYearEnd, suppliedAgeEnd);
		} else if (ageAtYearEnd != null) {
			calculatedAge = ageAtYearEnd;
		} else if (suppliedAgeEnd != null) {
			calculatedAge = Double.valueOf(suppliedAgeEnd);
		}

		logger.debug("{}: ending age of yield table has been determined to be {}", polygon, calculatedAge);

		return calculatedAge;
	}

	/**
	 * A range of projection years after the VDYP7 limits on calendar years are applied.
	 *
	 * @param startYear the first year, no earlier than {@link Vdyp7Constants#MIN_PROJECTION_YEAR}
	 * @param endYear   the last year, no earlier than <code>startYear</code>
	 */
	record ProjectionYears(int startYear, int endYear) {
	}

	/**
	 * Apply the calendar year limits of VDYP7CORE_RunVDYPModel (vdyp7vdypmodel.for lines 227 - 233): years at or before
	 * 1500 are treated as 1500, and a start year later than the end year is swapped with it.
	 * <p>
	 * The rest of VDYP7CORE_RunVDYPModel is ported in {@link #performProjection()}, with these differences:
	 * <ul>
	 * <li>When the requested range ends on the measurement year, VDYP7 does not run Forward and takes that year from
	 * Back. Here Forward runs for 0 years, because Forward results take precedence for that year (see
	 * <code>ProjectionResultsBuilder</code>).</li>
	 * <li>VDYP7 stores the stand age at the start of the results array (<code>startAge</code>, after limiting a
	 * negative stand age to 1). Nothing in VDYP8 reads that value, so it is not computed.</li>
	 * </ul>
	 *
	 * @param startYear the first requested year
	 * @param endYear   the last requested year
	 * @return the limited range
	 */
	static ProjectionYears limitProjectionYears(int startYear, int endYear) {

		if (startYear <= Vdyp7Constants.MIN_PROJECTION_YEAR) {
			startYear = Vdyp7Constants.MIN_PROJECTION_YEAR;
		}
		if (endYear <= Vdyp7Constants.MIN_PROJECTION_YEAR) {
			endYear = Vdyp7Constants.MIN_PROJECTION_YEAR;
		}
		if (startYear > endYear) {
			int swap = startYear;
			startYear = endYear;
			endYear = swap;
		}

		return new ProjectionYears(startYear, endYear);
	}

	private int adjustMeasurementYearAsNecessary(int year, double suppliedAge, double standAge) {

		var suppliedAgeStandAgeDiff = suppliedAge - standAge;
		var areFractionalAges = Math.round(suppliedAgeStandAgeDiff) != suppliedAgeStandAgeDiff;
		if (suppliedAgeStandAgeDiff >= 0) {
			year += (int) Math.round(areFractionalAges ? suppliedAgeStandAgeDiff - 0.5 : suppliedAgeStandAgeDiff);
		} else {
			year += (int) Math.round(areFractionalAges ? suppliedAgeStandAgeDiff + 0.5 : suppliedAgeStandAgeDiff);
		}

		return year;
	}

	private void generateYearToGrowFile(Path executionFolder, int measurementYear, int yearsToGrow)
			throws PolygonExecutionException {
		try {
			Path growToYearFile = Path.of(executionFolder.toString(), Vdyp7Constants.GROWTH_FILE_NAME);
			FileOutputStream growToYearOutputStream = new FileOutputStream(growToYearFile.toFile());
			try (var yearToGrowWriter = new VdypGrowToYearFileWriter(growToYearOutputStream)) {

				yearToGrowWriter.writePolygon(polygon, measurementYear + yearsToGrow);
			}
		} catch (IOException e) {
			throw new PolygonExecutionException(polygon.getFeatureId(), e);
		}
	}

	private Path generateStandControlFile(Path executionFolder) throws PolygonExecutionException {
		Path path = Path.of(executionFolder.toString(), Vdyp7Constants.STAND_FORWARD_CONTROL_FILE_NAME);
		try (var os = new FileOutputStream(path.toFile()); var writer = new ControlFileWriter(os)) {
			writer.writeComment("Automatically generated control file for a specific stand");
			// VTROL[1] = -1: per-polygon target year via vin_y1.dat, bypassing VDYP7's 1~400/1920~2400 range
			// constraint.
			writer.writeEntry(
					ControlKey.VTROL.sequence.get(),
					Stream.of(-1, 2, 2, 3, 1, 1).map(i -> Integer.toString(i)).map(s -> StringUtils.leftPad(s, 4))
							.collect(Collectors.joining(""))
			);
		} catch (IOException e) {
			throw new PolygonExecutionException(polygon.getFeatureId(), e);
		}
		return path;
	}

	/**
	 * Write the per-stand BACK control file, the BACK counterpart of {@link #generateStandControlFile(Path)}. It is
	 * passed to BACK after <code>VDYPBACK.CTR</code> so its entries override the template's. Adapted from
	 * <code>CreateVDYP7BackControl</code> (vdyp7controlwrite.for), which writes control variables
	 * <code>iYearsToBackGrow 0 2 3 1 0</code>.
	 *
	 * @param featureId       feature id of the polygon, for error reporting
	 * @param executionFolder execution folder of the projection type being processed
	 * @param startYear       the year BACK is to regress to
	 * @return the path of the file written
	 * @throws PolygonExecutionException if the file could not be written
	 */
	static Path generateBackStandControlFile(long featureId, Path executionFolder, int startYear)
			throws PolygonExecutionException {
		Path path = Path.of(executionFolder.toString(), Vdyp7Constants.STAND_BACK_CONTROL_FILE_NAME);
		try (var os = new FileOutputStream(path.toFile()); var writer = new ControlFileWriter(os)) {
			writer.writeComment("Automatically generated BACK control file for a specific stand");
			// VTROL[1]: VDYP7 writes the number of years to regress. BACK treats values <=400 as relative years, so
			// write the absolute start year instead to ensure correct interpretation. VTROL[4] = 3: output all years.
			// VTROL[6] = 1 (VDYP7 writes 0): BACK does not grow, so in VDYP8 this value only controls whether the
			// primary species details may be set more than once, which the shared initial processing does (SITEADD,
			// then VHDOM1). With 0, BACK fails with "PrimarySpeciesDetails can be set once only".
			writer.writeEntry(
					ControlKey.VTROL.sequence.get(),
					Stream.of(startYear, 0, 2, 3, 1, 1).map(i -> Integer.toString(i))
							.map(s -> StringUtils.leftPad(s, 4)).collect(Collectors.joining(""))
			);
		} catch (IOException e) {
			throw new PolygonExecutionException(featureId, e);
		}
		return path;
	}

	private void generateYieldTablesForPolygon() throws YieldTableGenerationException {
		logger.info("{}: performing Yield Table generation", polygon);
		try {
			componentRunner.generateYieldTables(context, polygon, state);
		} catch (YieldTableGenerationException e) {
			// These can be rethrown directly... wrap other exceptions in YieldTableGenerationException
			throw e;
		} catch (Exception e) {
			throw new YieldTableGenerationException(polygon.getFeatureId(), e);
		}
	}
}
