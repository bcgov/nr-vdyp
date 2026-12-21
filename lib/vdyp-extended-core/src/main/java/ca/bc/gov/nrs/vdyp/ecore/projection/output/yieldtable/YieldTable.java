package ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable;

import java.io.Closeable;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.common_calculators.BaseAreaTreeDensityDiameter;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.StandYieldCalculationException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.OutputFormat;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.StandYieldMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.UtilizationClassSet;
import ca.bc.gov.nrs.vdyp.ecore.projection.PolygonProjectionState;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionStageCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.ValidatedParameters;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Species;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Vdyp7Constants;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.utils.Utils;
import ca.bc.gov.nrs.vdyp.exceptions.FailedToGrowYoungStandException;
import ca.bc.gov.nrs.vdyp.exceptions.LayerMissingException;
import ca.bc.gov.nrs.vdyp.model.LayerType;
import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;
import ca.bc.gov.nrs.vdyp.model.VdypPolygon;
import ca.bc.gov.nrs.vdyp.model.VdypSpecies;
import ca.bc.gov.nrs.vdyp.si32.bec.BecZoneMethods;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SP0Name;
import ca.bc.gov.nrs.vdyp.sindex.calculators.SiteIndex2Height;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexAgeType;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.CommonCalculatorException;

public class YieldTable implements Closeable {

	public enum Category {
		LAYER_MOFVOLUMES, LAYER_MOFBIOMASS, SPECIES_MOFVOLUME, SPECIES_MOFBIOMASS, CFSBIOMASS, PROJECTION_MODE,
		POLYGON_ID, SECONDARY_HEIGHT, FILE_UPLOAD_METADATA, NONE
	}

	private static final Logger logger = LoggerFactory.getLogger(YieldTable.class);

	private final ProjectionContext context;
	private final ValidatedParameters params;

	private YieldTableWriter<? extends YieldTableRowBean> writer;
	private Path yieldTableFilePath;

	private int nextYieldTableNumber = 1;
	private OutputFormat outputFormat;

	public OutputFormat getOutputFormat() {
		return outputFormat;
	}

	private YieldTable(ProjectionContext context, OutputFormat outputFormat) throws YieldTableGenerationException {
		this.context = context;
		this.params = context.getParams();
		this.writer = buildYieldTableWriter(outputFormat);
		this.outputFormat = outputFormat;
	}

	public static YieldTable of(ProjectionContext context) throws YieldTableGenerationException {

		return new YieldTable(context, context.getParams().getOutputFormat());
	}

	public static YieldTable of(ProjectionContext context, OutputFormat outputFormat)
			throws YieldTableGenerationException {

		return new YieldTable(context, outputFormat);
	}

	static StandYieldCalculationException standYieldCalculationException(
			YieldTableRowContext rowContext, StandYieldMessageKind template, Object... args
	) {
		long featureId = rowContext.getPolygon().getFeatureId();
		if (rowContext.isPolygonTable()) {
			return new StandYieldCalculationException(featureId, template, args);
		}
		return new StandYieldCalculationException(
				featureId, rowContext.getLayerReportingInfo().getLayer().getLayerId(), template, args
		);
	}

	static StandYieldCalculationException
			standYieldCalculationException(YieldTableRowContext rowContext, Exception cause) {
		long featureId = rowContext.getPolygon().getFeatureId();
		if (rowContext.isPolygonTable()) {
			return new StandYieldCalculationException(featureId, cause);
		}
		return new StandYieldCalculationException(
				featureId, rowContext.getLayerReportingInfo().getLayer().getLayerId(), cause
		);
	}

	public void startGeneration() throws YieldTableGenerationException {
		writer.writeHeader();
	}

	public void generateYieldTableForPolygon(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {

		generateYieldTable(polygon, projectionResults, state, null, doGenerateDetailedTableHeader);
	}

	/**
	 * <b>lcl_GenerateYieldTable</b>
	 * <p>
	 * Generate a single yield table.
	 * <p>
	 *
	 * @param polygon                       the polygon for which a yield table is to be generated
	 * @param projectionResults             the result of projecting the polygon
	 * @param layerReportingInfo            the layer of the polygon. May be null, indicating that the yield table
	 *                                      summarizes information at the polygon level only.
	 * @param state                         the current state of the (completed) projection of <code>polygon</code>
	 * @param doGenerateDetailedTableHeader if true, displays all the expected details in the table header. If false,
	 *                                      only the table number is generated.
	 */
	public void generateYieldTableForPolygonLayer(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			LayerReportingInfo layerReportingInfo, boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {

		if (layerReportingInfo == null) {
			throw new IllegalArgumentException("generateYieldTableForPolygonLayer: layerReportingInfo cannot be null");
		}

		generateYieldTable(polygon, projectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader);
	}

	public void generateCfsBiomassTableForPolygon(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {
		generateCfsBiomassTable(polygon, projectionResults, state, null, doGenerateDetailedTableHeader);
	}

	public void generateCfsBiomassTableForPolygonLayer(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			LayerReportingInfo layerReportingInfo, boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {
		if (layerReportingInfo == null) {
			throw new IllegalArgumentException(
					"generateCfsBiomassTableForPolygonLayer: layerReportingInfo cannot be null"
			);
		}
		generateCfsBiomassTable(polygon, projectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader);
	}

	/**
	 * <b>lcl_GenerateCFSBiomassTable</b>
	 * <p>
	 * Generate a single CFS Biomass yield table.
	 * <p>
	 *
	 * @param polygon                       the polygon for which a yield table is to be generated
	 * @param projectionResults             the result of projecting the polygon
	 * @param state                         the current state of the (completed) projection of <code>polygon</code>
	 * @param layerReportingInfo            the layer of the polygon. May be null, indicating that the CFS Biomass yield
	 *                                      table summarizes information at the polygon level only.
	 * @param doGenerateDetailedTableHeader if true, displays all the expected details in the table header. If false,
	 *                                      only the table number is generated.
	 */
	public void generateCfsBiomassTable(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			LayerReportingInfo layerReportingInfo, boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {

		writer.setCFSCategories(context);

		// VDYP7's lcl_GenerateCFSBiomassTable does not determine the projected dominant species age.
		writeCategorizedYieldTable(
				polygon, projectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader, false
		);
	}

	/**
	 * Given the properly set categories generate a yield tale running only the relevant portions.
	 *
	 * @param polygon                                the polygon for which a yield table is to be generated
	 * @param projectionResults                      map of year to the result of projecting the polygon to that year
	 * @param state                                  the current state of the (completed) projection of
	 *                                               <code>polygon</code>
	 * @param layerReportingInfo                     the layer of the polygon. May be null, indicating that the CFS
	 *                                               Biomass yield * table summarizes information at the polygon level
	 *                                               only.
	 * @param doGenerateDetailedTableHeader          if true, displays all the expected details in the table header. If
	 *                                               false, * only the table number is generated.
	 * @param doDetermineProjectedDominantSpeciesAge if true, the projected dominant species age is determined before
	 *                                               the rows are generated (see
	 *                                               {@link #determineProjectedDominantSpeciesAgeAtFirstYieldsYear}), as
	 *                                               VDYP7 does for volume yield tables but not for CFS biomass tables.
	 * @throws YieldTableGenerationException in the event of a write error or calculation error
	 */
	private void writeCategorizedYieldTable(
			Polygon polygon, Map<Integer, VdypPolygon> projectionResults, PolygonProjectionState state,
			LayerReportingInfo layerReportingInfo, boolean doGenerateDetailedTableHeader,
			boolean doDetermineProjectedDominantSpeciesAge
	) throws YieldTableGenerationException {
		writer.recordPolygonProjectionState(state);

		// In the event a polygon/layer has no species it is impossible to actually create records but we still
		// potentially want logging
		boolean hasSpeciesToDisplay = (layerReportingInfo == null || !layerReportingInfo.getOrderedSpecies().isEmpty());

		// yldtable.c lines 3087 - 3088: VDYP7 does not compute the range of the table when the age at the measurement
		// year is unknown, so the table has no rows.
		boolean hasRowsToDisplay = hasSpeciesToDisplay && isAgeKnown(polygon, layerReportingInfo);

		// The row context of the table, which the row iterator takes over. Created here, before the first row is
		// established, so that the projected dominant species age is determined from the same context.
		YieldTableRowContext tableRowContext = null;
		if (hasRowsToDisplay) {
			tableRowContext = YieldTableRowContext.of(context, polygon, state, layerReportingInfo);
			if (doDetermineProjectedDominantSpeciesAge) {
				determineProjectedDominantSpeciesAgeAtFirstYieldsYear(tableRowContext, projectionResults);
			}
		}

		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_CULMINATION_VALUES) && hasRowsToDisplay) {
			YieldTableRowIterator culminationIterator = new YieldTableRowIterator(
					context, polygon, state, layerReportingInfo, 1
			);
			while (culminationIterator.hasNext()) {

				YieldTableRowContext rowContext = culminationIterator.next();
				if (rowIsToBeGenerated(rowContext)) {
					try {
						EntityVolumeDetails volume = getProjectedLayerStandVolumes(
								rowContext, projectionResults, layerReportingInfo.getLayer(),
								rowContext.getCurrentTableAge()
						);
						writer.recordCulminationValues(rowContext.getCurrentTableAge(), volume);
					} catch (Exception ex) {
						logger.error("Error occurred while recording culmination values", ex);
					}
				}
			}
		}

		writer.writePolygonTableHeader(
				polygon, Optional.ofNullable(layerReportingInfo), doGenerateDetailedTableHeader, nextYieldTableNumber
		);

		if (hasRowsToDisplay) {
			YieldTableRowIterator rowIterator = new YieldTableRowIterator(context, tableRowContext);
			while (rowIterator.hasNext()) {

				YieldTableRowContext rowContext = rowIterator.next();
				if (rowIsToBeGenerated(rowContext)) {
					generateYieldTableRow(rowContext, projectionResults, writer);
				}
			}
		}
		writer.writePolygonTableTrailer(nextYieldTableNumber);

		nextYieldTableNumber += 1;
	}

	private static boolean isAgeKnown(Polygon polygon, LayerReportingInfo layerReportingInfo) {
		var referenceYear = polygon.getReferenceYear();
		var age = layerReportingInfo == null ? polygon.determineStandAgeAtYear(referenceYear)
				: layerReportingInfo.getLayer().determineLayerAgeAtYear(referenceYear);
		return age != null;
	}

	public void endGeneration() throws YieldTableGenerationException {
		writer.writeTrailer();
	}

	private void generateYieldTable(
			Polygon polygon, Map<Integer, VdypPolygon> polygonProjectionResults, PolygonProjectionState state,
			LayerReportingInfo layerReportingInfo, boolean doGenerateDetailedTableHeader
	) throws YieldTableGenerationException {
		// For CSV and text report output, use prioritized categories so that "Both" (Volume + CFS Biomass)
		// produces a single combined table with both column sets on each row.
		if (outputFormat == OutputFormat.CSV_YIELD_TABLE || outputFormat == OutputFormat.TEXT_REPORT) {
			writer.setPrioritizedCurrentCategories(context);
		} else {
			writer.setMOFCategories(context);
		}

		writeCategorizedYieldTable(
				polygon, polygonProjectionResults, state, layerReportingInfo, doGenerateDetailedTableHeader, true
		);
	}

	/**
	 * <b>lcl_GenerateYieldTable</b> (yldtable.c lines 3261 - 3328) and <b>V7Ext_GetProjectedDomSpcsAgeAtYear</b>
	 * (vdyp7intutils.c)
	 * <p>
	 * Before generating the rows of a yield table, VDYP7 determines the age of the projected dominant species at the
	 * first year yields are valid, to compute a layer age offset. The offset itself was disabled on 2007/02/10 and is
	 * always zero (see {@link YieldTableRowContext}), but VDYP7 still performs the lookup, and the lookup has a lasting
	 * side effect: obtaining the yields of the projected dominant SP0 fills in the site information of an SP0 that had
	 * none on input (see {@link #copyPredictedSIAndHeightIfNotInput}). Every row of the table, including the rows
	 * before the first year with yields, then reports heights based on that site information. For example, the
	 * secondary species height is reported for those rows.
	 * <p>
	 * The species of the layer are visited in decreasing percentage order until the projected dominant species is
	 * found, exactly as VDYP7 does, so that only the SP0s VDYP7 visits are filled in.
	 *
	 * @param rowContext               a row context freshly created for the table, before any row is established. Its
	 *                                 layer is used, or the primary layer for a polygon table. It is not changed.
	 * @param polygonProjectionsByYear the projections, by year, of the layer's projection type
	 * @return the age of the projected dominant species at the first year yields are valid, or null if it could not be
	 *         determined. VDYP7 discards this value.
	 */
	Double determineProjectedDominantSpeciesAgeAtFirstYieldsYear(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear
	) {
		var polygon = rowContext.getPolygon();
		var state = rowContext.getPolygonProjectionState();
		Layer layer = rowContext.isPolygonTable() ? polygon.getPrimaryLayer()
				: rowContext.getLayerReportingInfo().getLayer();

		// V7Ext_GetSiteSpeciesComponent(V7EXT_SpcsNdx_1) must succeed.
		if (layer == null || layer.determineLeadingSp64(0) == null) {
			return null;
		}

		// V7Ext_GetFirstYearYieldsValid: the year is that of the polygon's primary projection type
		// (V7Int_DeterminePrimaryProjectionType).
		ProjectionTypeCode primaryProjectionType = null;
		for (var projectionType : ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST) {
			if (polygon.getLayerByProjectionType(projectionType) != null) {
				primaryProjectionType = projectionType;
				break;
			}
		}

		var layerProjectionType = layer.getAssignedProjectionType();
		if (primaryProjectionType == null
				|| !ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST.contains(layerProjectionType)
				|| !state.polygonWasProjected()) {
			return null;
		}

		Integer firstYearValidYields = state
				.getFirstYearValidYields(ProjectionStageCode.Initial, primaryProjectionType);
		if (firstYearValidYields == null || firstYearValidYields < Vdyp7Constants.MIN_CALENDAR_YEAR
				|| firstYearValidYields > Vdyp7Constants.MAX_CALENDAR_YEAR) {
			return null;
		}

		// The requested year must not precede the first year yields are valid for the layer itself.
		Integer layerFirstYearValidYields = state
				.getFirstYearValidYields(ProjectionStageCode.Initial, layerProjectionType);
		if (layerFirstYearValidYields != null && layerFirstYearValidYields > firstYearValidYields) {
			return null;
		}

		Double layerAgeAtYear = layer.determineLayerAgeAtYear(firstYearValidYields);
		if (layerAgeAtYear == null || layerAgeAtYear < 0.0) {
			return null;
		}

		int targetAge = layerAgeAtYear.intValue();

		for (Species species : layer.getSp64sByPercent()) {
			try {
				var speciesGrowthInfo = getProjectedLayerSpeciesGrowthInfo(
						rowContext, polygonProjectionsByYear, species, targetAge
				);
				if (speciesGrowthInfo.isDominantSiteSpecies()) {
					logger.debug(
							"{}: projected dominant species at first year yields are valid ({}) is {} with age {}",
							layer, firstYearValidYields, species.getSpeciesCode(), speciesGrowthInfo.speciesTotalAge()
					);
					return speciesGrowthInfo.speciesTotalAge();
				}
			} catch (StandYieldCalculationException e) {
				// VDYP7 continues with the next species when the growth information can't be obtained.
				logger.debug(
						"{}: unable to get growth information for species {} at age {}{}", layer,
						species.getSpeciesCode(), targetAge, e.getMessage() != null ? "; reason: " + e.getMessage() : ""
				);
			}
		}

		return null;
	}

	private YieldTableWriter<? extends YieldTableRowBean> buildYieldTableWriter(OutputFormat outputFormat)
			throws YieldTableGenerationException {

		YieldTableWriter<? extends YieldTableRowBean> builtWriter = switch (outputFormat) {
		case CSV_YIELD_TABLE -> CSVYieldTableWriter.of(context);
		case DCSV -> DCSVYieldTableWriter.of(context);
		case PLOTSY -> PLOTSYYieldTableWriter.of(context);
		case YIELD_TABLE -> TextYieldTableWriter.of(context);
		case TEXT_REPORT -> FullReportYieldTableWriter.of(context);
		default -> throw new IllegalStateException("Unrecognized output format " + outputFormat);
		};

		yieldTableFilePath = builtWriter.getYieldTableFilePath();

		return builtWriter;
	}

	/**
	 * <b>lcl_bDisplayCurrentYear</b>
	 * <p>
	 * Determine if the current year needs to be dumped to the yield table.
	 * <p>
	 * This routine is necessary because there may be gaps in the overall age range that needs to be excluded. This
	 * routine finds such conditions and any others that may require a particular row that would have otherwise been
	 * displayed become suppressed.
	 *
	 * @param rowContext the context of the row in question
	 */
	private boolean rowIsToBeGenerated(YieldTableRowContext rowContext) {

		var doDisplayRow = true;
		String reasonNotDisplayed = null;

		if (rowContext.getCurrentTableYear() == null) {
			reasonNotDisplayed = MessageFormat.format("current year {0} is null", rowContext.getCurrentTableYear());
			doDisplayRow = false;
		}

		// Does the current year lie in the gap (if any)?
		if (doDisplayRow //
				&& rowContext.getYearAtGapStart() != null //
				&& rowContext.getCurrentTableYear() > rowContext.getYearAtGapStart() //
				&& rowContext.getCurrentTableYear() < rowContext.getYearAtGapEnd()) {

			reasonNotDisplayed = MessageFormat.format(
					"current year {0} falls in gap [{1}, {2}]", rowContext.getCurrentTableYear(),
					rowContext.getYearAtGapStart(), rowContext.getYearAtGapEnd()
			);
			doDisplayRow = false;
		}

		// Does the current year lie outside of the range (if any)?
		if (doDisplayRow && rowContext.getYearAtStartAge() != null //
				&& (rowContext.getCurrentTableYear() < rowContext.getYearAtStartAge() //
						|| rowContext.getCurrentTableYear() > rowContext.getYearAtEndAge())) {

			reasonNotDisplayed = MessageFormat.format(
					"current year {0} not in year range [{1}, {2}]", rowContext.getCurrentTableYear(),
					rowContext.getYearAtStartAge(), rowContext.getYearAtEndAge()
			);
			doDisplayRow = false;
		}

		if (doDisplayRow) {

			reasonNotDisplayed = "current row is neither age row nor year row";

			doDisplayRow = false;

			if (rowContext.getCurrentYearIsYearRow()
					&& params.containsOption(ExecutionOption.DO_INCLUDE_YEAR_ROWS_IN_YIELD_TABLE)) {
				reasonNotDisplayed = null;
				doDisplayRow = true;
			}

			if (rowContext.getCurrentYearIsAgeRow()
					&& params.containsOption(ExecutionOption.DO_INCLUDE_AGE_ROWS_IN_YIELD_TABLE)) {
				reasonNotDisplayed = null;
				doDisplayRow = true;
			}

			if (rowContext.getCurrentTableAge() == null || rowContext.getCurrentTableAge() < 0) {
				reasonNotDisplayed = MessageFormat
						.format("current table age {0} is null or less than zero", rowContext.getCurrentTableAge());
				doDisplayRow = false;
			}
		}

		if (params.containsOption(ExecutionOption.DO_FORCE_REFERENCE_YEAR_INCLUSION_IN_YIELD_TABLES)
				&& rowContext.getCurrentTableYear().equals(rowContext.getMeasurementYear())) {
			doDisplayRow = true;
		} else if (params.containsOption(ExecutionOption.DO_FORCE_CURRENT_YEAR_INCLUSION_IN_YIELD_TABLES)
				&& rowContext.getCurrentTableYear().equals(rowContext.getNowYear())) {
			doDisplayRow = true;
		} else if (params.getYearForcedIntoYieldTable() != null
				&& rowContext.getCurrentTableYear().equals(params.getYearForcedIntoYieldTable())) {
			doDisplayRow = true;
		}

		if (!doDisplayRow) {
			logger.info(
					"{}: excluding row for year {} from yield table. Reason: {}",
					rowContext.getLayerReportingInfo() == null ? rowContext.getPolygon()
							: rowContext.getLayerReportingInfo(),
					rowContext.getCurrentTableYear(), reasonNotDisplayed
			);
		}

		return doDisplayRow;
	}

	/**
	 * <b>lcl_PrintYieldTableRow</b>
	 * <p>
	 * Writes <code>row</code> out to <code>writer</code>.
	 *
	 * @param rowContext               the context of the row to be written
	 * @param polygonProjectionsByYear Map of years to projected Polygon values
	 * @param writer                   the target writer
	 * @throws YieldTableGenerationException
	 */
	private void generateYieldTableRow(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear,
			YieldTableWriter<? extends YieldTableRowBean> writer
	) throws YieldTableGenerationException {

		var polygon = rowContext.getPolygon();
		var layer = rowContext.isPolygonTable() ? null : rowContext.getLayerReportingInfo().getLayer();

		var targetAge = rowContext.getCurrentTableAgeToRequest() - rowContext.getLayerAgeOffset();

		// Awaiting the implementation of DCSV...
		//
		// Integer DCSVLayerFieldOffset = null;
		// if (!rowContext.isPolygonTable()) {
		// if (rowContext.getLayerReportingInfo().getSourceLayerID() == 0) {
		// DCSVLayerFieldOffset = 0;
		// } else if (rowContext.getLayerReportingInfo().getSourceLayerID() == 1) {
		// DCSVLayerFieldOffset = DCSVField.DCSV_OFld__RS_FIRST - DCSVField.DCSV_OFld__R1_FIRST;
		// }
		// }

		Double percentStockable;
		if (rowContext.isPolygonTable()) {
			percentStockable = polygon.getPercentStockable();
		} else {
			percentStockable = polygon.determineStockabilityByProjectionType(layer.getAssignedProjectionType());
		}

		writer.startNewRecord();

		try {
			writer.recordPolygonAndLayerDetails(this.nextYieldTableNumber, rowContext);

			writer.recordCalendarYearAndLayerAge(rowContext);

			writer.recordSpeciesComposition(rowContext);

			Double secondaryHeight = null;
			try {
				EntityGrowthDetails growthDetails = null;
				EntityVolumeDetails volumeDetails = null;

				try {
					if (rowContext.isPolygonTable()) {
						growthDetails = getProjectedPolygonGrowthInfo(rowContext, polygonProjectionsByYear, targetAge);
						volumeDetails = getProjectedPolygonVolumes(rowContext, polygonProjectionsByYear, targetAge);
					} else {
						growthDetails = getProjectedLayerStandGrowthInfo(
								rowContext, polygonProjectionsByYear, layer, targetAge
						);
						volumeDetails = getProjectedLayerStandVolumes(
								rowContext, polygonProjectionsByYear, layer, targetAge
						);
					}

					if (Utils.safeGet(growthDetails.basalArea()) <= 0
							|| Utils.safeGet(growthDetails.treesPerHectare()) <= 0.0) {
						// since one or both of basal area and tph are null, null out diameter, too.
						growthDetails = new EntityGrowthDetails(
								growthDetails.siteIndex(), growthDetails.dominantHeight(), growthDetails.loreyHeight(),
								null, growthDetails.treesPerHectare(), growthDetails.basalArea()
						);
					}
				} catch (StandYieldCalculationException e) {
					logger.warn(
							"{}: unable to get growth or volume details{}", polygon,
							e.getMessage() != null ? "; reason: " + e.getMessage() : ""
					);

					// Continue, knowing the growthDetails and/or volumeDetails may be null.
				}

				if (context.getParams()
						.containsOption(ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE)
						&& !rowContext.isPolygonTable()) {
					// VDYP-14 (yldtable.c): VDYP7 reports a secondary height only when the layer has at least two
					// site species (V7Ext_GetNumSiteSpecies >= 2). PA and PL, and C and Y, combine into one site
					// species, so a layer of only those pairs has no secondary height.
					var layerSiteSpecies = layer.getSiteSpecies();
					if (layerSiteSpecies != null && layerSiteSpecies.size() >= 2) {
						var secondarySp0 = layer.determineLeadingSp0(1);
						if (secondarySp0 != null && !secondarySp0.getSpeciesByPercent().isEmpty()) {
							var secondarySp64 = secondarySp0.getSpeciesByPercent().get(0);
							var speciesGrowthDetails = getProjectedLayerSpeciesGrowthInfo(
									rowContext, polygonProjectionsByYear, secondarySp64, targetAge
							).growthDetails();
							secondaryHeight = speciesGrowthDetails.dominantHeight();
						}
					}
				}

				Double dominantHeight = growthDetails != null ? growthDetails.dominantHeight() : null;
				Layer layerToCheck = null;
				if (rowContext.isPolygonTable()) {
					var primaryLayer = polygon.findPrimaryLayerByProjectionType(ProjectionTypeCode.UNKNOWN);
					if (primaryLayer != null) {
						layerToCheck = primaryLayer;
					} else {
						logger.warn(
								"{}: unable to get leading species dominant height since polygon has no primary layer",
								polygon
						);
					}
				} else if (rowContext.getLayerReportingInfo()
						.getProcessedAsVDYP7Layer() != ProjectionTypeCode.VETERAN) {
					layerToCheck = layer;
				}
				if (layerToCheck != null) {
					dominantHeight = layerToCheck.determineLeadingSiteSpeciesHeight(targetAge);
				}
				writer.recordSiteInformation(
						percentStockable, growthDetails != null ? growthDetails.siteIndex() : null, dominantHeight,
						secondaryHeight
				);

				if (growthDetails != null && volumeDetails != null) {

					writer.recordGrowthDetails(growthDetails, volumeDetails);
					if (!rowContext.isPolygonTable()) {
						if (rowContext.getPolygonProjectionState().getFirstYearYieldsDisplayed(layer) == null
								&& growthDetails.basalArea() != null) {

							rowContext.getPolygonProjectionState()
									.setFirstYearYieldsDisplayed(layer, rowContext.getCurrentTableYear());
						}

						if (writer.isCurrentlyWritingCategory(Category.SPECIES_MOFVOLUME)
								&& !layer.getDoSuppressPerHAYields()) {
							int spIndex = 1;
							var vdypLayer = getProjectedLayer(polygonProjectionsByYear, targetAge, layer);
							if (vdypLayer != null) {
								Map<Species, Integer> duplicateOccurrencesBySpecies = new IdentityHashMap<>();
								// This seems to fix some Species Volume Tolerance bugs. It does not seem like it SHOULD
								// be correct but it does currently match
								var specAsSupplied = layer.getSp64sAsSupplied();
								for (Species sp64 : specAsSupplied) {
									int duplicateOccurrenceIndex = duplicateOccurrencesBySpecies.getOrDefault(sp64, 0);
									duplicateOccurrencesBySpecies.put(sp64, duplicateOccurrenceIndex + 1);
									var vdypSpecies = vdypLayer.getSpeciesBySp0(sp64.getStand().getSp0Code());
									if (vdypSpecies != null) {
										var mofBiomassFactor = BecZoneMethods.mofBiomassCoefficient(
												layer.getPolygon().getBecZone(), sp64.getSpeciesCode()
										);
										var speciesVolumeDetails = getProjectionLayerSpeciesVolumes(
												sp64, vdypSpecies, mofBiomassFactor, duplicateOccurrenceIndex
										);
										writer.recordPerSpeciesVolumeInfo(
												spIndex++, speciesVolumeDetails.getLeft(),
												speciesVolumeDetails.getRight()
										);
									}
								}
							}
						}
					}

					if (writer.isCurrentlyWritingCategory(Category.CFSBIOMASS)) {
						CfsBiomassVolumeDetails cfsBiomass;
						if (rowContext.isPolygonTable()) {
							cfsBiomass = CfsBiomassCalculator
									.calculateBiomassPolygonVolumeDetails(volumeDetails, polygon);
						} else {
							cfsBiomass = CfsBiomassCalculator
									.calculateBiomassLayerVolumeDetails(volumeDetails, polygon, layer);
						}
						writer.recordCfsBiomassDetails(volumeDetails, cfsBiomass);
					}
				}

				if (context.getParams().containsOption(ExecutionOption.DO_INCLUDE_PROJECTION_MODE_IN_YIELD_TABLE)) {
					if (rowContext.getCurrentTableYear() == null) {
						throw new IllegalStateException("CurrentTableYear is null in generateYieldTableRow");
					}

					Integer currentTableYear = rowContext.getCurrentTableYear();

					String projectionMode;
					if (currentTableYear == rowContext.getMeasurementYear()) {
						projectionMode = "Ref";
					} else if (currentTableYear == rowContext.getNowYear()) {
						projectionMode = "Crnt";
					} else if (currentTableYear.equals(params.getYearForcedIntoYieldTable())) {
						projectionMode = "Spcl";
					} else if (rowContext.getYearAtDeath() != null && currentTableYear >= rowContext.getYearAtDeath()) {
						projectionMode = "Atck";
					} else if (currentTableYear < rowContext.getMeasurementYear()) {
						projectionMode = "Back";
					} else {
						projectionMode = "Frwd";
					}

					writer.recordMode(projectionMode);
				}

				// if the format is text report we need to record the dominant species at this age for the Site Curve
				// table from the report
				if (outputFormat == OutputFormat.TEXT_REPORT) {
					String dominantSpeciesCode = null;
					Layer primaryLayer = polygon.findPrimaryLayerByProjectionType(ProjectionTypeCode.UNKNOWN);
					if (primaryLayer != null
							&& rowContext.getPolygonProjectionState().layerWasProjected(primaryLayer)) {
						// look through the sp0s as supplied until you find the dominant one, then record the sp0 code
						// to the writer
						// this is to replace the overkill from V7Ext_GetProjectedLayerGroupGrowthInfo which is only
						// used for WinVDYP7 to determine the dominant species at any given age increment
						// calling obtain stand yield is slight overkill here but it is the least code duplication
						// there is a fiar bit of boiler plate to access a specifics stand information
						for (Stand sp0 : primaryLayer.getSp0sAsSupplied()) {
							if (sp0 != null) {
								LayerYields yield = obtainStandYield(
										rowContext, polygonProjectionsByYear, primaryLayer, sp0,
										rowContext.getCurrentTableAge()
								);
								if (yield.bYieldsPredicted() && yield.isDominantSp0()) {
									dominantSpeciesCode = yield.sp0Name();
									break; // exit at the first dominant species found
								}

							}
						}
					}
					if (dominantSpeciesCode != null) {
						writer.recordDominantSpeciesByAge(rowContext.getCurrentTableAge(), dominantSpeciesCode);
					}
				}
			} catch (StandYieldCalculationException e) {
				logger.warn(
						"{}: encountered StandYieldCalculationException during yield table row generation{}",
						layer == null ? polygon : layer, e.getMessage() == null ? "" : ": " + e.getMessage()
				);
			}
		} finally {
			writer.endRecord(rowContext);
		}
	}

	private double addSafe(double x, double y) {
		return (x < 0) ? y : x + y;
	}

	/**
	 * <b>V7Ext_GetProjectedPolygonGrowthInfo</b>
	 * <p>
	 * Obtains the density, height, basal area and diameter information for the entire polygon at the age requested.
	 * <p>
	 * <b>NOTES</b>
	 * <p>
	 * Note that certain layers may not have been projected. As a result, those layers will not be included or
	 * considered in the returned polygon values.
	 * <p>
	 * When supplying a Total Age to return Growth Information, the Total Age for a polygon is considered to be the
	 * Total Age of the Primary Layer.
	 * <p>
	 * The returned values for this routine always reflect:
	 * <ul>
	 * <li>For Site Index, Dominant Height and Lorey Height: These values are the same as for the Primary Layer.
	 *
	 * <li>For TPH, Basal Area and Diameter: These values are based on the aggregate of all projected layers.
	 * </ul>
	 *
	 * @param rowContext               the row object into which the growth information is written
	 * @param polygonProjectionsByYear the result of the projection of the polygon and year given in <code>row</code>.
	 * @throws StandYieldCalculationException
	 */
	private EntityGrowthDetails getProjectedPolygonGrowthInfo(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, int totalAge
	) throws StandYieldCalculationException {

		if (totalAge < Vdyp7Constants.MIN_SPECIES_AGE || totalAge > Vdyp7Constants.MAX_SPECIES_AGE) {
			throw standYieldCalculationException(
					rowContext, StandYieldMessageKind.AGE_OUT_OF_RANGE, Vdyp7Constants.MIN_SPECIES_AGE,
					Vdyp7Constants.MAX_SPECIES_AGE
			);
		}

		var primaryLayer = rowContext.getPolygon().getPrimaryLayer();
		if (primaryLayer == null) {
			throw standYieldCalculationException(rowContext, new LayerMissingException(LayerType.PRIMARY));
		}

		var primaryLayerAge0Year = primaryLayer.determineYearAtAge(0);

		Double siteIndex = null;
		Double dominantHeight = null;
		Double loreyHeight = null;

		double totalTreesPerHectare = 0;
		double totalBasalArea = 0;

		for (var layer : rowContext.getPolygon().getLayers().values()) {

			if (rowContext.getPolygonProjectionState().layerWasProjected(layer)) {

				var layerAge0Year = layer.determineYearAtAge(0);
				int ageOffset = primaryLayerAge0Year - layerAge0Year;
				var ageToRequest = totalAge + ageOffset;

				if (ageToRequest >= 0) {
					var layerGrowthInfo = getProjectedLayerStandGrowthInfo(
							rowContext, polygonProjectionsByYear, layer, ageToRequest
					);

					if (layer.getAssignedProjectionType() == ProjectionTypeCode.PRIMARY) {
						siteIndex = layerGrowthInfo.siteIndex();
						dominantHeight = layerGrowthInfo.dominantHeight();
						loreyHeight = layerGrowthInfo.loreyHeight();
					}

					if (layerGrowthInfo.treesPerHectare() != null && layerGrowthInfo.basalArea() != null) {
						totalTreesPerHectare += layerGrowthInfo.treesPerHectare();
						totalBasalArea += layerGrowthInfo.basalArea();
					}
				}
			}
		}

		Double totalDiameter = computeDiameter(totalTreesPerHectare, totalBasalArea);

		return new EntityGrowthDetails(
				siteIndex, dominantHeight, loreyHeight, totalDiameter, totalTreesPerHectare, totalBasalArea
		);
	}

	/**
	 * <b>V7Ext_GetProjectedPolygonVolumes</b>
	 * <p>
	 * Obtains the yields summarized at the polygon level for a specific stand total age.
	 * <p>
	 * Note that certain layers may not have been processed. As a result, those layers may result in no volumes despite
	 * the presence of volumes on other layers.
	 *
	 * @param rowContext               the meta values of the row being generated
	 * @param polygonProjectionsByYear the projections, by year, of this polygon
	 * @param targetAge                the age (of the primary layer) for this row
	 * @return the volume details for the given polygon
	 * @throws StandYieldCalculationException
	 */
	private EntityVolumeDetails getProjectedPolygonVolumes(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, int targetAge
	) throws StandYieldCalculationException {

		Double wholeStemVolume = 0.0;
		Double closeUtilizationVolume = 0.0;
		Double cuVolumeLessDecay = 0.0;
		Double cuVolumeLessDecayWastage = 0.0;
		Double cuVolumeLessDecayWastageBreakage = 0.0;

		var polygon = rowContext.getPolygon();
		var primaryLayer = polygon.getPrimaryLayer();

		if (primaryLayer == null) {
			throw new IllegalStateException(
					MessageFormat.format("{0}: primary layer not found", rowContext.getPolygon())
			);
		}

		var primaryLayerYearAtAge = primaryLayer.determineYearAtAge(0);

		for (var layer : polygon.getLayers().values()) {

			if (rowContext.getPolygonProjectionState().polygonWasProjected()) {

				var layerYearAtAge = layer.determineYearAtAge(0);
				var ageOffset = primaryLayerYearAtAge - layerYearAtAge;
				var ageToRequest = targetAge + ageOffset;

				if (ageToRequest > 0) {
					var layerVolumeDetails = getProjectedLayerStandVolumes(
							rowContext, polygonProjectionsByYear, layer, ageToRequest
					);

					if (layerVolumeDetails.wholeStemVolume() != null) {
						if (layerVolumeDetails.wholeStemVolume() != null) {
							wholeStemVolume += layerVolumeDetails.wholeStemVolume();
						}
						if (layerVolumeDetails.closeUtilizationVolume() != null) {
							closeUtilizationVolume += layerVolumeDetails.closeUtilizationVolume();
						}
						if (layerVolumeDetails.cuVolumeLessDecay() != null) {
							cuVolumeLessDecay += layerVolumeDetails.cuVolumeLessDecay();
						}
						if (layerVolumeDetails.cuVolumeLessDecayWastage() != null) {
							cuVolumeLessDecayWastage += layerVolumeDetails.cuVolumeLessDecayWastage();
						}
						if (layerVolumeDetails.cuVolumeLessDecayWastageBreakage() != null) {
							cuVolumeLessDecayWastageBreakage += layerVolumeDetails.cuVolumeLessDecayWastageBreakage();
						}
					}
				}
			}
		}

		return new EntityVolumeDetails(
				wholeStemVolume, closeUtilizationVolume, cuVolumeLessDecay, cuVolumeLessDecayWastage,
				cuVolumeLessDecayWastageBreakage
		);
	}

	/**
	 * <b>V7Int_GetProjectedLayerStandGrowthInfo</b>
	 * <p>
	 * Obtains the density, height, basal area and diameter information for the entire stand at a specific layer at the
	 * age requested.
	 * <p>
	 * <b>NOTES</b>
	 * <p>
	 * This is the internal implementation of the routine 'V7Int_GetProjectedLayerStandGrowthInfo'.
	 * <ul>
	 * <li>Note that certain layers may not have been processed. As a result, those layers may result in no growth info
	 * despite the presence of growth info on other layers.
	 *
	 * <li>Now allow the retrieval of growth information for layers that were not processed.
	 *
	 * <li>Based on direction from Sam Otukol, prevent projected (forward) heights from shrinking below input height.
	 * Also, prevent projected (backwards) heights from exceeding input height.
	 *
	 * <li>Also, copy the TPH and BA forward for non-processed layers.
	 *
	 * <li>Also, fill in Diameter when computable from BA and TPH and not already being returned.
	 *
	 * <li>When BA/TPH is not projected but available on input, copy it over as the projected BA/TPH.
	 *
	 * <li>Relaxed the above constraint so that either of input BA and TPH are copied individually over to the Projected
	 * BA/TPH.
	 *
	 * <li>Relax the constraint so that if the per hectare yields were suppressed (because of IPSCB206), we will also
	 * want input BA/TPH copied forward.
	 *
	 * <li>Added support for optionally turning the substitution of BA/TPH on or off.
	 * </ul>
	 *
	 * @param rowContext               the row object into which the growth information is written
	 * @param polygonProjectionsByYear the result of projecting the polygon (all years)
	 * @param layer                    the source of the growth information
	 * @param totalAge                 year for which the growth information is to be retrieved
	 * @throws StandYieldCalculationException
	 */
	private EntityGrowthDetails getProjectedLayerStandGrowthInfo(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, Layer layer,
			int totalAge
	) throws StandYieldCalculationException {

		var leadingSpeciesSp0 = layer.getSp0sByPercent().get(0);
		var layerWasProcessed = rowContext.getPolygonProjectionState()
				.didRunProjection(layer.getAssignedProjectionType());

		Double siteIndex = null;
		if (leadingSpeciesSp0 != null) {
			siteIndex = leadingSpeciesSp0.getSpeciesGroup().getSiteIndex();
			if (siteIndex == null) {
				siteIndex = layer.getSp0sAsSupplied().get(0).getSpeciesGroup().getSiteIndex();
			}
		}

		var projectionYear = layer.determineYearAtAge(totalAge);

		var layerYields = obtainStandYield(rowContext, polygonProjectionsByYear, layer, null, totalAge);

		double diameter = layerYields.diameter();
		double treesPerHectare = layerYields.treesPerHectare();
		double basalArea = layerYields.basalArea(); // VDYP7 uses fBasalArea125, but populates that property with the
													// sum for the selected utilization classes, not the 12.5+ classes
		double dominantHeight = layerYields.dominantHeight();

		var measurementYear = layer.getPolygon().getReferenceYear();

		if (layer.getDoSuppressPerHAYields()) {
			diameter = treesPerHectare = basalArea = Vdyp7Constants.EMPTY_DECIMAL;
			logger.debug("{}: per-hectare projected values were suppressed", layer);
		}

		if (!layer.getDoSuppressPerHAYields() && !layerWasProcessed) {
			if (treesPerHectare == Vdyp7Constants.EMPTY_DECIMAL) {
				treesPerHectare = Utils.safeGet(layer.getTreesPerHectare());
				logger.debug(
						"{}: non-processed layer => using reference trees-per-hectare {}", layer,
						layer.getTreesPerHectare()
				);
			}

			if (basalArea == Vdyp7Constants.EMPTY_DECIMAL) {
				basalArea = Utils.safeGet(layer.getBasalArea());
				logger.debug("{}: non-processed layer => using reference basal area {}", layer, layer.getBasalArea());
			}
		}

		Double suppliedDominantHeight = null;
		if (leadingSpeciesSp0 != null && leadingSpeciesSp0.getSpeciesGroup().getDominantHeight() != null) {
			suppliedDominantHeight = leadingSpeciesSp0.getSpeciesGroup().getDominantHeight();
		}

		// Projected height (going forward) must never be less the reference height.
		// Projected height (going backwards) must never exceed the reference height.

		if (projectionYear != Vdyp7Constants.EMPTY_INT && measurementYear != null && suppliedDominantHeight != null) {

			if (projectionYear >= measurementYear && dominantHeight < suppliedDominantHeight) {

				logger.debug(
						"Projected dominant height {} in {} is less than supplied dominant height {}"
								+ " on or after measurement year {}. Setting dominant height to supplied (\"reference\") height",
						dominantHeight, projectionYear, suppliedDominantHeight, measurementYear
				);

				dominantHeight = suppliedDominantHeight;
			} else if (projectionYear < measurementYear && dominantHeight > suppliedDominantHeight) {

				logger.debug(
						"Projected dominant height {} in {} is greater than supplied dominant height {}"
								+ " before measurement year {}. Setting dominant height to supplied (\"reference\") height",
						dominantHeight, projectionYear, suppliedDominantHeight, measurementYear
				);

				dominantHeight = suppliedDominantHeight;
			}
		}

		// If projected BA/TPH were not supplied but are available on input, copy
		// the available values over to projected. This also implies that diameter should
		// be computed as well.
		//
		// Further suppress this action if there is a VDYP7 Yield row predicted for
		// the year in question.
		//
		// Relax the constraint so that if the per hectare yields were suppressed
		// (because of IPSCB206), we will also want input BA/TPH copied forward.
		//
		// Added support for optionally turning the substitution of BA/TPH on or off.

		if ( (!layerYields.bYieldsPredicted() || layer.getDoSuppressPerHAYields())
				&& context.getParams().containsOption(ExecutionOption.DO_ALLOW_BA_AND_TPH_VALUE_SUBSTITUTION)
				&& basalArea == Vdyp7Constants.EMPTY_DECIMAL && treesPerHectare == Vdyp7Constants.EMPTY_DECIMAL) {

			boolean didCopyBasalArea = false;
			boolean didCopyTreesPerHectare = false;

			if (layer.getBasalArea() != null) {
				diameter = Vdyp7Constants.EMPTY_DECIMAL;
				basalArea = layer.getBasalArea();
				didCopyBasalArea = true;

				logger.debug(
						"{}: projected basal area not available. Copying supplied value {} to projected value", layer,
						layer.getBasalArea()
				);
			}

			if (layer.getTreesPerHectare() != null) {
				diameter = Vdyp7Constants.EMPTY_DECIMAL;
				treesPerHectare = layer.getTreesPerHectare();
				didCopyTreesPerHectare = true;

				logger.debug(
						"{}: projected trees-per-hectare not available. Copying supplied value {} to projected value",
						layer, layer.getTreesPerHectare()
				);
			}

			if (didCopyBasalArea && didCopyTreesPerHectare) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER
						)
				);
				layer.getPolygon().addCheckedMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER
						)
				);
			} else if (didCopyBasalArea) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER
						)
				);
			} else if (didCopyTreesPerHectare) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER
						)
				);
			}
		}

		if (diameter <= 0 && basalArea >= 0 && treesPerHectare >= 0) {
			diameter = computeDiameter(treesPerHectare, basalArea);
			logger.debug(
					"{}: diameter computed from basal area/trees-per-hectare ({}. {} -> {})", layer, basalArea,
					treesPerHectare, diameter
			);
		}

		return new EntityGrowthDetails(
				siteIndex, dominantHeight, layerYields.loreyHeight(), diameter, treesPerHectare, basalArea
		);
	}

	/**
	 * <b>V7Int_GetProjectedLayerStandVolumes</b>
	 * <p>
	 * Obtains the yields summarized at the layer level for a specific stand total age.
	 * <p>
	 * Note that certain layers may not have been processed. As a result, those layers may result in no volumes despite
	 * the presence of volumes on other layers.
	 *
	 * @param rowContext               the meta values of the row being generated
	 * @param polygonProjectionsByYear the projections, by year, of this polygon
	 * @param layer                    the layer for which the projection values are to be retrieved
	 * @param targetAge                the age (of the primary layer) for this row
	 * @return the volume details for the given layer
	 * @throws StandYieldCalculationException
	 */
	private EntityVolumeDetails getProjectedLayerStandVolumes(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, Layer layer,
			int targetAge
	) throws StandYieldCalculationException {

		Double wholeStemVolume = 0.0;
		Double closeUtilizationVolume = 0.0;
		Double cuVolumeLessDecay = 0.0;
		Double cuVolumeLessDecayWastage = 0.0;
		Double cuVolumeLessDecayWastageBreakage = 0.0;

		boolean layerWasProjected = rowContext.getPolygonProjectionState().layerWasProjected(layer);

		if (layerWasProjected && !layer.getDoSuppressPerHAYields()) {
			var layerYields = obtainStandYield(rowContext, polygonProjectionsByYear, layer, null, targetAge);

			wholeStemVolume = layerYields.wholeStemVolume();
			closeUtilizationVolume = layerYields.closeUtilizationVolume();
			cuVolumeLessDecay = layerYields.cuVolumeLessDecay();
			cuVolumeLessDecayWastage = layerYields.cuVolumeLessDecayWastage();
			cuVolumeLessDecayWastageBreakage = layerYields.cuVolumeLessDecayWastageBreakage();
		}

		return new EntityVolumeDetails(
				wholeStemVolume, closeUtilizationVolume, cuVolumeLessDecay, cuVolumeLessDecayWastage,
				cuVolumeLessDecayWastageBreakage
		);
	}

	/**
	 * The result of {@link #getProjectedLayerSpeciesGrowthInfo}.
	 *
	 * @param growthDetails         the growth details of the species
	 * @param speciesTotalAge       the projected total age of the species (VDYP7: fSpeciesTotalAge)
	 * @param isDominantSiteSpecies VDYP7: bDomSiteSpcs. True if the SP0 of the species was projected as dominant at the
	 *                              requested age and the species is the first SP64 of that SP0.
	 */
	record SpeciesGrowthInfo(EntityGrowthDetails growthDetails, Double speciesTotalAge, boolean isDominantSiteSpecies) {
	}

	/**
	 * <b>V7Ext_GetProjectedLayerSpeciesGrowthInfo</b>
	 * <p>
	 * Obtains the density, height, basal area and diameter information for a specific species at a specific layer at
	 * the age requested. <b>NOTES</b>
	 * <ul>
	 * <li>Note that certain layers may not have been processed. As a result, those layers may result in no growth info
	 * despite the presence of growth info on other layers.
	 *
	 * <li>When processing stands which have secondary species which match the primary species at the SP0 and have
	 * different site information supplied, we need to add special case processing which will generate an age and height
	 * based on the original supplied age and height. See Cam's Feb 6, 2004 e-mail for details.
	 *
	 * <li>Return a Dominant Site Species flag for the projected data if the VDYP7 calculations determined that the
	 * requested species was the first supplied SP64 of its corresponding SP0 group and that SP0 group was flagged as
	 * dominant in the output calculations.
	 *
	 * <li>Allow the retrieval of growth information for layers that were not processed.
	 *
	 * <li>Prevent projected (forward) heights from shrinking below input height. Also, prevent projected (backwards)
	 * heights from exceeding input height. This check would apply to the leading site species.
	 * <p>
	 * Also, fill in Diameter when computable from BA and TPH and not already being returned.
	 *
	 * <li>When BA/TPH is not projected but available on input, copy it over as the projected BA/TPH. Pro-rate by
	 * species percent on input.
	 *
	 * <li>Relax the above constraint so that either of input BA and TPH are copied individually over to the Projected
	 * BA/TPH.
	 *
	 * <li>Further suppress this action if there is a VDYP7 Yield row predicted for the year in question.
	 *
	 * <li>Relax the constraint so that if the per hectare yields were suppressed (because of IPSCB206), we will also
	 * want input BA/TPH copied forward.
	 *
	 * <li>Added support for optionally turning the substitution of BA/TPH on or off.
	 * </ul>
	 *
	 * @param rowContext               the meta values of the row being generated
	 * @param polygonProjectionsByYear the projections, by year, of this polygon
	 * @param species                  the Species in question
	 * @param targetAge                the age of the containing Layer
	 * @return the growth information of the species
	 *
	 * @throws StandYieldCalculationException
	 */
	private SpeciesGrowthInfo getProjectedLayerSpeciesGrowthInfo(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, Species species,
			int targetAge
	) throws StandYieldCalculationException {

		if (targetAge < Vdyp7Constants.MIN_SPECIES_AGE || Vdyp7Constants.MAX_SPECIES_AGE < targetAge) {
			throw new StandYieldCalculationException(
					species.getStand().getLayer().getPolygon().getFeatureId(),
					species.getStand().getLayer().getLayerId(), species.getSpeciesCode(),
					StandYieldMessageKind.AGE_OUT_OF_RANGE, Double.valueOf(Vdyp7Constants.MIN_SPECIES_AGE),
					Double.valueOf(Vdyp7Constants.MAX_SPECIES_AGE)
			);
		}

		var stand = species.getStand();
		var layer = stand.getLayer();
		var polygon = layer.getPolygon();

		var measurementYear = polygon.getReferenceYear();

		var layerYields = obtainStandYield(rowContext, polygonProjectionsByYear, layer, stand, targetAge);

		double factor = determineSpeciesProjectionFactor(species, 0);

		Double siteIndex = species.getSiteIndex();
		Double speciesTotalAge = species.getTotalAge() == null ? null : layerYields.speciesAge();
		Double dominantHeight = species.getDominantHeight() == null ? null : layerYields.dominantHeight();
		double loreyHeight = layerYields.loreyHeight();
		Double diameter = layer.getDoSuppressPerHAYields() ? null : layerYields.diameter();
		Double treesPerHectare = layer.getDoSuppressPerHAYields() ? null : layerYields.treesPerHectare() * factor;
		Double basalArea = layer.getDoSuppressPerHAYields() ? null : layerYields.basalArea125cm() * factor;

		// 2004/11/30: an SP64 is dominant if its SP0 is projected as dominant for the requested year and it was the
		// first SP64 of that SP0.
		boolean isDominantSiteSpecies = layerYields.bYieldsPredicted() && layerYields.isDominantSp0()
				&& !stand.getSpeciesByPercent().isEmpty() && stand.getSpeciesByPercent().get(0) == species;

		if (species.getTotalAge() != null && species.getSiteIndex() != null && species.getYearsToBreastHeight() != null
				&& (!species.getTotalAge().equals(stand.getSpeciesGroup().getTotalAge())
						|| !species.getSiteIndex().equals(stand.getSpeciesGroup().getSiteIndex()) || !species
								.getYearsToBreastHeight().equals(stand.getSpeciesGroup().getYearsToBreastHeight()))) {
			// Determine the age of the stand based on the difference between
			// the SP0 starting total age and the SP64 starting total age and the
			// age we are projecting to.

			speciesTotalAge += (species.getTotalAge() - stand.getSpeciesGroup().getTotalAge());

			// Compute a species height at that new age.TODO this should use species total age...
			dominantHeight = species.determineDominantHeightFromAgeAndSiteIndex();
		}

		// Projected Height (going forward) must never be less the reference
		// height for that species.
		//
		// Projected Height (going backwards) must never exceed the reference
		// height for that species.
		//
		// We only perform this comparison for species in which there is a reference
		// height supplied.

		if (measurementYear != null && species.getSuppliedDominantHeight() != null) {

			var projectionYear = layer.determineYearAtAge(targetAge);

			if (projectionYear >= measurementYear
					&& (Double.isNaN(dominantHeight) || dominantHeight < species.getSuppliedDominantHeight())) {

				logger.debug(
						"Projected dominant height ({}) in {} is less than supplied dominant height ({}) on or after to measurement year {}."
								+ "Setting dominant height to reference height.",
						dominantHeight, projectionYear, species.getSuppliedDominantHeight(), measurementYear
				);
				dominantHeight = species.getSuppliedDominantHeight();
			} else if (projectionYear < measurementYear && dominantHeight > species.getSuppliedDominantHeight()) {

				logger.debug(
						"Projected dominant height ({}) in {} is greater than supplied dominant height ({}) prior to measurement year {}."
								+ "Setting dominant height to reference height.",
						dominantHeight, projectionYear, species.getSuppliedDominantHeight(), measurementYear
				);
				dominantHeight = species.getSuppliedDominantHeight();
			}
		}

		// If either projected BA or TPH were not supplied but are available on
		// input, copy those not supplied to projected. This also implies that
		// diameter should be computed as well.
		//
		// This logic is always performed whether or not there is a previous error.
		//
		// And: further suppress this action if there is a VDYP7 Yield row predicted
		// for the year in question.
		//
		// And: relax the constraint so that if the per hectare yields were suppressed
		// (because of IPSCB206), we will also want input BA/TPH copied forward.
		//
		// Added support for optionally turning the substitution of BA/TPH on or off.

		var hasResults = layerYields.bYieldsPredicted() && !layer.getDoSuppressPerHAYields();
		var doAllowSubstitution = context.getParams()
				.containsOption(ExecutionOption.DO_ALLOW_BA_AND_TPH_VALUE_SUBSTITUTION);
		if (basalArea == null && treesPerHectare == null && !hasResults && doAllowSubstitution) {

			var didCopyBasalArea = false;
			var didCopyTreesPerHectare = false;
			var percentToUse = species.getSpeciesPercent();

			if (layer.getBasalArea() != null) {
				diameter = null;
				basalArea = layer.getBasalArea() * percentToUse / 100.0;
				didCopyBasalArea = true;

				logger.debug(
						"Projected basal area for species {} not available. Copying input basal area {} protated ({}) to projected value {}",
						species, layer.getBasalArea(), percentToUse, basalArea
				);
			}

			if (layer.getTreesPerHectare() != null) {
				diameter = null;
				treesPerHectare = layer.getTreesPerHectare() * percentToUse / 100.0;
				didCopyTreesPerHectare = true;

				logger.debug(
						"Projected trees-per-hectare for species {} not available. Copying input trees-per-hectare {} protated ({}) to projected value {}",
						species, layer.getTreesPerHectare(), percentToUse, treesPerHectare
				);
			}

			if (didCopyBasalArea && didCopyTreesPerHectare) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.species(species).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER
						)
				);
				layer.getPolygon().addCheckedMessage(
						builder -> builder.species(species).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER
						)
				);
			} else if (didCopyBasalArea) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.species(species).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER
						)
				);
			} else if (didCopyTreesPerHectare) {
				layer.getPolygon().addCheckedMessage(
						builder -> builder.species(species).details(
								ReturnCode.ERROR_LAYERNOTPROCESSED, MessageSeverityCode.INFORMATION,
								PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER
						)
				);
			}
		}

		if (diameter == null && basalArea != null && treesPerHectare != null) {
			diameter = computeDiameter(treesPerHectare, basalArea);
		}

		return new SpeciesGrowthInfo(
				new EntityGrowthDetails(siteIndex, dominantHeight, loreyHeight, diameter, treesPerHectare, basalArea),
				speciesTotalAge, isDominantSiteSpecies
		);
	}

	/**
	 * VDYP7 rotates duplicate SP64 percentages statefully across repeated calls for the same merged species. In Java we
	 * emit duplicate layer entries explicitly, so callers pass the zero-based occurrence of the duplicate being
	 * rendered.
	 */
	static double determineSpeciesProjectionFactor(Species species, int duplicateOccurrenceIndex) {

		Validate.notNull(species, "species");

		var standSpeciesPercent = species.getStand().getSpeciesGroup().getSpeciesPercent();
		if (species.getSpeciesPercent() <= 0.0 || standSpeciesPercent <= 0.0) {
			return 1.0;
		}

		double factor = species.getSpeciesPercent() / standSpeciesPercent;
		if (species.getNDuplicates() <= 0) {
			return factor;
		}

		double suppliedPercent = determineSuppliedSpeciesPercent(species, duplicateOccurrenceIndex);
		if (suppliedPercent <= 0.0) {
			logger.debug(
					"{}: unable to determine supplied duplicate percent for occurrence {}; using aggregate percent {}",
					species, duplicateOccurrenceIndex, species.getSpeciesPercent()
			);
			return factor;
		}

		return factor * suppliedPercent / species.getSpeciesPercent();
	}

	private static double determineSuppliedSpeciesPercent(Species species, int duplicateOccurrenceIndex) {

		int duplicateCount = species.getNDuplicates();
		int suppliedCount = duplicateCount + 1;
		int normalizedOccurrenceIndex = Math.floorMod(duplicateOccurrenceIndex, suppliedCount);

		double summedDuplicatePercents = 0.0;
		for (int i = 0; i < duplicateCount; i++) {
			var duplicatePercent = species.getPercentsPerDuplicate().get(i);
			if (duplicatePercent == null) {
				return species.getSpeciesPercent();
			}
			summedDuplicatePercents += duplicatePercent;
		}

		if (normalizedOccurrenceIndex == 0) {
			return species.getSpeciesPercent() - summedDuplicatePercents;
		}

		var duplicatePercent = species.getPercentsPerDuplicate().get(normalizedOccurrenceIndex - 1);
		if (duplicatePercent == null) {
			return species.getSpeciesPercent();
		}

		return duplicatePercent;
	}

	/**
	 * Get the projected layer for the given input layer and target age.
	 *
	 * @param polygonProjectionsByYear a map of projected polygons by calendar year
	 * @param targetAge                the target age for which to retrieve the projected layer
	 * @param layer                    the input layer for which to find the corresponding projected layer
	 * @return the projected layer corresponding to the input layer and target age, or null if no such layer exists
	 * @throws StandYieldCalculationException if an error occurs while retrieving the projected layer
	 */
	private VdypLayer getProjectedLayer(Map<Integer, VdypPolygon> polygonProjectionsByYear, int targetAge, Layer layer)
			throws StandYieldCalculationException {
		VdypLayer vdypLayer = null;
		Integer calendarYear = getCalendarYear(layer, targetAge);

		var projectedPolygon = polygonProjectionsByYear.get(calendarYear);

		if (projectedPolygon != null) {

			LayerType layerType = getLayerType(layer.getAssignedProjectionType());

			vdypLayer = projectedPolygon.getLayers().get(layerType);
		}
		return vdypLayer;
	}

	/**
	 * V7Ext_GetProjectedLayerSpeciesVolumes
	 * <p>
	 * Obtains the yields summarized at the layer species for a specific stand total age.
	 * <p>
	 * Note that certain layers may not have been processed. As a result, those layers may result in no volumes despite
	 * the presence of volumes on other layers.
	 *
	 * @param sp64             the sp64 in question
	 * @param vdypSpecies      the projected VdypSpecies for the given sp64, layer and target age. This is required as
	 *                         the VdypSpecies contains the volume information by utilization class which is required to
	 *                         perform the MoF biomass calculation.
	 * @param mofBiomassFactor the factor by which to reduce the MoF biomass value
	 *
	 * @return a VolumeInfo record containing the volume information for the given species and age.
	 * @throws StandYieldCalculationException when a failure occurs during yield calculations
	 */
	private Pair<EntityVolumeDetails /* volume */, EntityVolumeDetails /* MoF biomass */>
			getProjectionLayerSpeciesVolumes(
					Species sp64, VdypSpecies vdypSpecies, double mofBiomassFactor, int duplicateOccurrenceIndex
			) throws StandYieldCalculationException {

		EntityVolumeDetails volumeDetails = null;
		EntityVolumeDetails mofBiomassDetails = null;
		boolean detailsComputed = false;

		double totalBiomassWS = 0.0;
		double totalBiomassCU = 0.0;
		double totalBiomassD = 0.0;
		double totalBiomassDW = 0.0;
		double totalBiomassDWB = 0.0;

		var percentageRatio = determineSpeciesProjectionFactor(sp64, duplicateOccurrenceIndex);
		var specUcReportingLevel = context.getParams().getUtils().get(SP0Name.forText(sp64.getStand().getSp0Code()));

		if (vdypSpecies != null) {

			float wholeStemVolumeFloat = (float) specUcReportingLevel
					.sumOf(vdypSpecies.getWholeStemVolumeByUtilization());
			Double wholeStemVolume = null;
			if (wholeStemVolumeFloat != Vdyp7Constants.EMPTY_DECIMAL) {
				wholeStemVolume = Double.valueOf(wholeStemVolumeFloat) * percentageRatio;
			}

			float cuVolumeFloat = (float) specUcReportingLevel
					.sumOf(vdypSpecies.getCloseUtilizationVolumeByUtilization());
			Double cuVolume = null;
			if (cuVolumeFloat != Vdyp7Constants.EMPTY_DECIMAL) {
				cuVolume = Double.valueOf(cuVolumeFloat) * percentageRatio;
			}

			float cuVolumeLessDecayFloat = (float) specUcReportingLevel
					.sumOf(vdypSpecies.getCloseUtilizationVolumeNetOfDecayByUtilization());
			Double cuVolumeLessDecay = null;
			if (cuVolumeLessDecayFloat != Vdyp7Constants.EMPTY_DECIMAL) {
				cuVolumeLessDecay = Double.valueOf(cuVolumeLessDecayFloat) * percentageRatio;
			}

			float cuVolumeLessDecayWasteFloat = (float) specUcReportingLevel
					.sumOf(vdypSpecies.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization());
			Double cuVolumeLessDecayWaste = null;
			if (cuVolumeLessDecayWasteFloat != Vdyp7Constants.EMPTY_DECIMAL) {
				cuVolumeLessDecayWaste = Double.valueOf(cuVolumeLessDecayWasteFloat) * percentageRatio;
			}

			float cuVolumeLessDecayWasteBreakageFloat = (float) specUcReportingLevel
					.sumOf(vdypSpecies.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization());
			Double cuVolumeLessDecayWasteBreakage = null;
			if (cuVolumeLessDecayWasteBreakageFloat != Vdyp7Constants.EMPTY_DECIMAL) {
				cuVolumeLessDecayWasteBreakage = Double.valueOf(cuVolumeLessDecayWasteBreakageFloat) * percentageRatio;
			}

			totalBiomassWS = addSafe(totalBiomassWS, wholeStemVolume * mofBiomassFactor);
			totalBiomassCU = addSafe(totalBiomassCU, cuVolume * mofBiomassFactor);
			totalBiomassD = addSafe(totalBiomassD, cuVolumeLessDecay * mofBiomassFactor);
			totalBiomassDW = addSafe(totalBiomassDW, cuVolumeLessDecayWaste * mofBiomassFactor);
			totalBiomassDWB = addSafe(totalBiomassDWB, cuVolumeLessDecayWasteBreakage * mofBiomassFactor);

			volumeDetails = new EntityVolumeDetails(
					wholeStemVolume, cuVolume, cuVolumeLessDecay, cuVolumeLessDecayWaste, cuVolumeLessDecayWasteBreakage
			);

			mofBiomassDetails = new EntityVolumeDetails(
					totalBiomassWS, totalBiomassCU, totalBiomassD, cuVolumeLessDecayWaste, totalBiomassDWB
			);

			detailsComputed = true;
		}

		if (!detailsComputed) {
			volumeDetails = new EntityVolumeDetails(null, null, null, null, null);
			mofBiomassDetails = new EntityVolumeDetails(null, null, null, null, null);
		}

		return new ImmutablePair<EntityVolumeDetails, EntityVolumeDetails>(volumeDetails, mofBiomassDetails);
	}

	/**
	 * <b>V7Int_ObtainStandYield</b>
	 * <p>
	 * Extract the appropriate yield from the stand at the requested age. This method requires that the given layer was
	 * projected.
	 *
	 * @param rowContext
	 * @param layer        the specific layer within the polygon for which yields are to be generated
	 * @param stand        the particular SP0 in the layer for which yield information is requested. If null, summary
	 *                     information for the whole layer is retrieved.
	 * @param ageToRequest the layer total age for which yields are to be generated
	 * @throws YieldTableGenerationException
	 */
	LayerYields obtainStandYield(
			YieldTableRowContext rowContext, Map<Integer, VdypPolygon> polygonProjectionsByYear, Layer layer,
			Stand stand, int ageToRequest
	) throws StandYieldCalculationException {

		Validate.notNull(rowContext, "YieldTable.obtainStandYield(): rowContext must not be null");
		Validate.notNull(layer, "YieldTable.obtainStandYield(): layer must not be null");
		Validate.inclusiveBetween(
				Vdyp7Constants.MIN_SPECIES_AGE, Vdyp7Constants.MAX_SPECIES_AGE, ageToRequest,
				MessageFormat.format(
						"YieldTable.obtainStandYield(): ageToRequest value {0} must be at least one", ageToRequest
				)
		);
		var polygon = layer.getPolygon();

		Integer calendarYear = getCalendarYear(layer, ageToRequest);
		if (!rowContext.getPolygonProjectionState().layerWasProjected(layer)) {
			return adjustYieldsForProjectionType(
					layer.getAssignedProjectionType(), ageToRequest,
					getUnprojectedStandYields(layer, stand, calendarYear)
			);
		}
		var projectionType = layer.getAssignedProjectionType();
		LayerType layerType = getLayerType(projectionType);

		// Obtain the yields at the requested age.

		// If the initial processing results ended up indicating a
		// code of -14, we will not attempt to obtain projected
		// values. This return code indicates the stand will never
		// reach productive status and therefore there will never
		// be projected values.
		//
		// This is not an error. It indicates the stand lies on
		// some very poor ground for growing trees.

		boolean doReprojectHeight;

		switch (projectionType) {
		case VETERAN:
		case DO_NOT_PROJECT:
		case UNKNOWN:
			doReprojectHeight = true;
			break;
		case DEAD:
		case PRIMARY:
		case REGENERATION:
		case RESIDUAL:
			doReprojectHeight = false;
			break;
		default:
			throw new IllegalStateException("Unknown projection type " + projectionType);
		}

		var initialProcessingResult = rowContext.getPolygonProjectionState()
				.getProcessingResults(ProjectionStageCode.Initial, projectionType);

		if (layerType != null
				&& initialProcessingResult.map(r -> r instanceof FailedToGrowYoungStandException).orElse(false)) {
			throw standYieldCalculationException(rowContext, new FailedToGrowYoungStandException());
		}

		LayerYields layerYields = null;
		Species sp0;
		if (stand == null) {
			sp0 = layer.getSp0sByPercent().get(0).getSpeciesGroup();
		} else {
			sp0 = stand.getSpeciesGroup();
		}

		// vdyp7intpolystats.c lines 3920 - 3956: VDYP7 reuses the yields it last obtained for the layer unless they
		// hold no data (Rule 1), were obtained for a different SP0 or for the whole layer (Rule 2), or were obtained
		// for a different calendar year (Rule 3). VDYP8 obtains the yields again in every case, but records whether
		// VDYP7 would have reused them, because some adjustments are only made when the yields are reused.
		var requestedYield = new Layer.LastRequestedYield(stand == null ? null : sp0.getSpeciesCode(), calendarYear);
		boolean isReusingYields = requestedYield.equals(layer.getLastRequestedYield());
		layer.setLastRequestedYield(null);

		// vdyp7core_requestyeardata
		var projectedPolygon = polygonProjectionsByYear.get(calendarYear);
		if (projectedPolygon != null && layerType != null) {
			var projectedLayer = projectedPolygon.getLayers().get(layerType);
			var projectedSp0 = projectedLayer == null ? null : projectedLayer.getSpeciesBySp0(sp0.getSpeciesCode());

			/*
			 * If a stand has too small of a species percentage it can be dropped entirely from the projected data. This
			 * species should still produce an age ane height (like all unprojected stands)
			 */
			if (projectedSp0 != null) {
				// VDYP7 projects the polygon over the entire requested range of years using some
				// combination of Forward and Back. In VDYP8 we currently -do not- support Back,
				// and so some years may be missing from polygonProjectionsByYear.

				if (stand == null) {
					layerYields = getYields(rowContext, calendarYear, projectedSp0, projectedLayer);
				} else {
					layerYields = getYields(rowContext, calendarYear, projectedSp0);
				}
				layer.setLastRequestedYield(requestedYield);
			} else if (stand == null || stand == layer.determineLeadingSp0(0)) {
				PolygonMessageKind kind = PolygonMessageKind.NO_PROJECTED_DATA;
				final String specText = stand != null ? "species " + sp0.getSpeciesCode() : "the layer";
				if (rowContext.getCurrentYearIsAgeRow()) {
					kind = PolygonMessageKind.NO_PROJECTED_DATA_NO_YEAR;
				}
				final var reportKind = kind;
				polygon.addCheckedMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.ERROR_SPECIESNOTFOUND, MessageSeverityCode.INFORMATION, reportKind, specText,
								ageToRequest, calendarYear
						)
				);
			}
		}

		if (layerYields == null) {
			if (layer.getFirstAgeWithYields() == 0) {
				layer.setAgeRequestedWithoutYields(true);
			}
			layerYields = getUnprojectedStandYields(layer, stand, calendarYear);
		} else if (layer.isAgeRequestedWithoutYields()) {
			layer.setFirstAgeWithYields(ageToRequest);
			layer.setAgeRequestedWithoutYields(false);
		}

		if (isReusingYields && projectedHeightMissingButSupplied(stand, layerYields)) {
			doReprojectHeight = true;
		}

		if (copyPredictedSIAndHeightIfNotInput(stand, layerYields)) {
			doReprojectHeight = true;
		}

		// vdyp7intpolystats.c lines 4501 - 4604: the height is only reprojected when VDYP7 predicted yields
		// for the year. When it did not, getUnprojectedStandYields has already computed the height.
		if (layerYields.bYieldsPredicted() && doReprojectHeight) {
			layerYields = reprojectHeight(layer, stand, calendarYear, layerYields);
		}

		return adjustYieldsForProjectionType(projectionType, ageToRequest, layerYields);
	}

	/**
	 * adjustYieldsForProjectionType vdyp7intpolystats.c lines 4608 - 4638
	 * <p>
	 * Massage growth and yield values based on Projection Type.
	 * <p>
	 * 00114: For Veteran layers, the requested age was frozen to the Reference Year when requesting growth and yield
	 * values, but projected Veteran layer ages need to move with time. The reported species age is therefore set to the
	 * requested age. All other values, including the dominant height, are left as obtained at the Reference Year.
	 *
	 * @param projectionType the projection type of the layer for which yields were obtained
	 * @param ageToRequest   the layer total age that was requested
	 * @param layerYields    the yields obtained for the layer
	 * @return the adjusted yields; <code>layerYields</code> itself if no adjustment applies
	 */
	LayerYields adjustYieldsForProjectionType(
			ProjectionTypeCode projectionType, int ageToRequest, LayerYields layerYields
	) {
		if (projectionType == ProjectionTypeCode.VETERAN) {
			logger.debug("Setting Veteran Projected Age to Requested Age: {}", ageToRequest);

			return layerYields.withSpeciesAge(ageToRequest);
		}

		return layerYields;
	}

	/**
	 * The height VDYP7 reports for a species without yields whose height can not be determined, so that the species at
	 * least exists above ground.
	 */
	static final double UNPROJECTED_NOMINAL_DOMINANT_HEIGHT = 0.01;

	/**
	 * vdyp7intpolystats.c lines 4305 - 4485
	 * <p>
	 * Determine the species age and dominant height for a year in which no yields were predicted. The height is
	 * computed from the site information of the SP0, following <b>V7Int_AgeSIToHt</b>: when the site index is missing
	 * or below {@link Vdyp7Constants#LOW_SITE_INDEX_THRESHOLD}, the height is the input height in every year, including
	 * the years before the species was established, or {@link #UNPROJECTED_NOMINAL_DOMINANT_HEIGHT} without an input
	 * height.
	 *
	 * @param layer        the layer for which yields were requested
	 * @param stand        the SP0 for which yields were requested. If null, the leading site SP0 of the layer is used.
	 * @param calendarYear the calendar year of the request
	 * @return yields containing only a species age and a dominant height
	 * @throws StandYieldCalculationException if the height calculation fails
	 */
	LayerYields getUnprojectedStandYields(Layer layer, Stand stand, int calendarYear)
			throws StandYieldCalculationException {
		double dominantHeight = 0.0;
		double speciesAge = 0.0;
		String sp0Name = null;
		if (stand == null && layer != null) {
			stand = layer.determineLeadingSp0(0);
		}
		if (stand != null) {
			sp0Name = stand.getSp0Code();
			Integer standAge = stand.determineSpeciesAgeAtYear(calendarYear);
			if (standAge != null && hasSiteCurveButLowSiteIndex(stand.getSpeciesGroup())) {
				// V7Int_AgeSIToHt: with a low or missing site index, the projected height is the height at input.
				speciesAge = Math.max(standAge, 0);
				Double inputHeight = stand.getSpeciesGroup().getDominantHeight();
				if (inputHeight != null && inputHeight >= 0.0) {
					dominantHeight = inputHeight;
					addSpeciesTooShortMessage(layer, stand, dominantHeight, speciesAge, sp0Name);
				} else {
					// vdyp7intpolystats.c lines 4424 - 4435: VDYP7 keeps a nominal height when the height is invalid.
					dominantHeight = UNPROJECTED_NOMINAL_DOMINANT_HEIGHT;
				}
			} else if (standAge != null && standAge > 0
					&& stand.getSpeciesGroup().getSiteCurve() != SiteIndexEquation.SI_NO_EQUATION
					&& stand.getSpeciesGroup().getSiteIndex() != null
					&& stand.getSpeciesGroup().getYearsToBreastHeight() != null) {
				try {
					speciesAge = standAge;
					dominantHeight = SiteIndex2Height.ageSiteIndexToHeight(
							stand.getSpeciesGroup().getSiteCurve(), speciesAge, SiteIndexAgeType.SI_AT_TOTAL,
							stand.getSpeciesGroup().getSiteIndex(), stand.getSpeciesGroup().getYearsToBreastHeight()
					);
					if (dominantHeight >= 0) {
						addSpeciesTooShortMessage(layer, stand, dominantHeight, speciesAge, sp0Name);
					}
				} catch (CommonCalculatorException ex) {
					throw new StandYieldCalculationException(
							stand.getLayer().getPolygon().getFeatureId(), stand.getLayer().getLayerId(), ex
					);
				}
			}

			if (standAge == null) {
				// vdyp7intpolystats.c lines 4438 - 4444: the height can not be computed without a species age.
				dominantHeight = Vdyp7Constants.EMPTY_DECIMAL;
			} else {
				dominantHeight = clampInvalidDominantHeight(dominantHeight);
			}
		}

		double unprojectedBasalArea = Vdyp7Constants.EMPTY_DECIMAL;
		double unprojectedTph = Vdyp7Constants.EMPTY_DECIMAL;
		double unprojectedDiameter = Vdyp7Constants.EMPTY_DECIMAL;

		return new LayerYields(
				false, false /* not dominant */, sp0Name, calendarYear, speciesAge, dominantHeight, 0.0, 0.0,
				unprojectedDiameter, unprojectedTph, 0.0, 0.0, 0.0, 0.0, 0.0, unprojectedBasalArea,
				unprojectedBasalArea, unprojectedBasalArea, 0.0, 0
		);
	}

	/**
	 * vdyp7intpolystats.c lines 4399 - 4422: when a height was computed for a year without yields, VDYP7 reports that
	 * the species is too short to generate yields. The message is only reported for the primary layer of the polygon.
	 * <p>
	 * VDYP7 reports a secondary SP0 suppressed next to a tall leading SP0 (vdyp7intperform.c lines 4136 - 4157) with
	 * the same message code for the same stand component, so V7Int_AddProcessingMessage does not report it again.
	 */
	private static void addSpeciesTooShortMessage(Layer layer, Stand stand, double height, double age, String sp0Name) {
		Polygon polygon = layer.getPolygon();
		boolean isSuppressed = polygon.getMessages().stream().anyMatch(
				m -> m.getKind() == PolygonMessageKind.SECONDARY_SPECIES_SUPRESSED && m.getArgument(0) == stand
		);
		if (polygon.getPrimaryLayer() == layer && !isSuppressed) {
			polygon.addCheckedMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.INFORMATION,
							PolygonMessageKind.SPECIES_TOO_SHORT, height, age, sp0Name
					)
			);
		}
	}

	private static boolean hasSiteCurveButLowSiteIndex(Species sp0) {
		return sp0.getSiteCurve() != null && sp0.getSiteCurve() != SiteIndexEquation.SI_NO_EQUATION
				&& (sp0.getSiteIndex() == null || sp0.getSiteIndex() < Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD);
	}

	double clampInvalidDominantHeight(double dominantHeight) {
		return dominantHeight < 0.0 ? 0.1 : dominantHeight;
	}

	/**
	 * vdyp7intpolystats.c lines 4235 - 4250
	 * <p>
	 * 2006/03/17: Catch the problem of the projected species not having a projected height even though the
	 * corresponding input species does. In that case the height must be reprojected.
	 * <p>
	 * VDYP7 makes this check only when the yields of the previous request for the layer are reused, so the caller must
	 * apply the result only in that case (see {@link Layer#getLastRequestedYield()}). Freshly obtained yields are not
	 * checked. For example, VDYP7 Back writes no site information for non-primary species, so in back grown years the
	 * secondary species height obtained for the yield table is missing and VDYP7 reports it as blank.
	 *
	 * @param stand       the SP0 for which yields were obtained. If null, the check does not apply.
	 * @param layerYields the yields obtained for the stand
	 * @return <code>true</code> if the height must be reprojected, and <code>false</code> otherwise.
	 */
	boolean projectedHeightMissingButSupplied(Stand stand, LayerYields layerYields) {
		return stand != null && layerYields.bYieldsPredicted() && layerYields.dominantHeight() < 0.0
				&& stand.getSpeciesGroup().getDominantHeight() != null
				&& stand.getSpeciesGroup().getDominantHeight() >= 0.0;
	}

	/**
	 * copyPredictedSIAndHeightIfNotInput vdyp7intpolystats.c lines 4276 - 4303 2004/10/27: Based on e-mails from Cam,
	 * we now check if the returned species information has site information while the input data does not.
	 *
	 * If the returned species does have site information when the supplied species does not, this generally indicates
	 * that the leading species has become the dominant species although this may not always be the case.
	 *
	 * If we do get a new set of site values, these values will be based on the internally generated dominant height
	 * used by the VDYP7 model and does not reflect the dominant height reported back to the caller. Because of this, we
	 * need to fill in the input site information and then recompute the projected height. The reprojected height will
	 * come later in the process.
	 *
	 * 2004/10/30: Following on from the above comments and Cam's latest e-mail. We will no longer get the Extended Core
	 * Modules to fill in site information. Instead, we will rely on values generated by VDYP7.
	 *
	 * It seems IF we have projected yields we want to set this in the input data. The only reason I could see to do
	 * this is to PREVENT the supression of this same data later.
	 *
	 * @return <code>true</code> if the site information was filled in, in which case the height must be reprojected
	 *         (vdyp7intpolystats.c line 4291), and <code>false</code> otherwise.
	 */
	boolean copyPredictedSIAndHeightIfNotInput(Stand stand, LayerYields layerYields) {
		if (stand != null && layerYields.bYieldsPredicted() && layerYields.dominantHeight() >= 0.0
				&& stand.getSpeciesGroup().getDominantHeight() == null) {
			stand.getSpeciesGroup().setTotalAge(layerYields.speciesAge());
			stand.getSpeciesGroup().setDominantHeight(layerYields.dominantHeight());
			stand.getSpeciesGroup().setSiteIndex(layerYields.siteIndex());

			Species leadingSpecies = stand.getSpeciesByPercent().get(0);
			leadingSpecies.setTotalAge(layerYields.speciesAge());
			leadingSpecies.setDominantHeight(layerYields.dominantHeight());
			leadingSpecies.setSiteIndex(layerYields.siteIndex());

			return true;
		}

		return false;
	}

	/**
	 * reprojectHeight vdyp7intpolystats.c lines 4501 - 4604
	 * <p>
	 * 2004/09/10: Occasionally a projected species will generate yields and yet not receive a projected age even though
	 * one was supplied on the input side. This is true apparently for Vet layer secondary species. This is also
	 * apparently true when a leading species loses its site identity to a secondary identical species:
	 *
	 * <pre>
	 *    e.g.  YC 30, HW 30, CW 30, BA 10 --> C (CW) 60, H (HW) 30, B (BA) 10
	 * </pre>
	 *
	 * Fill in the missing age, if required, and explicitly recompute the stand height from the input site information
	 * of the stand.
	 *
	 * @param layer        the layer for which yields were obtained
	 * @param stand        the SP0 for which yields were obtained. If null, the leading site SP0 of the layer is used.
	 * @param calendarYear the calendar year at which the yields apply
	 * @param layerYields  the yields obtained from the projection
	 * @return a copy of <code>layerYields</code> with the species age and dominant height recomputed. The dominant
	 *         height is <code>EMPTY_DECIMAL</code> if it cannot be computed, including when the years to breast height
	 *         is missing and cannot be computed.
	 */
	LayerYields reprojectHeight(Layer layer, Stand stand, int calendarYear, LayerYields layerYields) {

		// V7Int_DetermineLeadingSiteSP0
		if (stand == null) {
			stand = layer.determineLeadingSp0(0);
		}

		double speciesAge = layerYields.speciesAge();
		double dominantHeight = Vdyp7Constants.EMPTY_DECIMAL;

		if (stand != null) {
			Species sp0 = stand.getSpeciesGroup();

			// The age of the SP64 of the leading SP0 was not reported, so recompute it.
			if (speciesAge < 0.0 && sp0.getTotalAge() != null) {
				Integer recomputedAge = stand.determineSpeciesAgeAtYear(calendarYear);
				speciesAge = recomputedAge == null ? Vdyp7Constants.EMPTY_DECIMAL : recomputedAge;
			}

			// Check if we can compute a projected height.
			if (speciesAge >= 0.0 && sp0.getSiteIndex() != null && sp0.getSiteCurve() != null
					&& sp0.getSiteCurve() != SiteIndexEquation.SI_NO_EQUATION) {

				if (sp0.getYearsToBreastHeight() == null) {
					try {
						sp0.setYearsToBreastHeight(
								SiteTool.yearsToBreastHeight(sp0.getSiteCurve(), sp0.getSiteIndex())
						);
					} catch (CommonCalculatorException ex) {
						// VDYP7 stores the SiteTool error code as the years to breast height and carries on.
						logger.warn(
								"{}: unable to compute years to breast height from site curve {} and site index {}{}",
								stand, sp0.getSiteCurve(), sp0.getSiteIndex(),
								ex.getMessage() == null ? "" : ": " + ex.getMessage()
						);
					}
				}

				if (sp0.getYearsToBreastHeight() == null
						&& sp0.getSiteIndex() >= Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD) {
					// Without years to breast height, VDYP7 fails to compute the height. A low site index does not
					// need years to breast height, since the input height is used instead.
					logger.debug("{}: dominant height cannot be reprojected without years to breast height", stand);
				} else {
					// V7Int_AgeSIToHt
					Double height = sp0.determineDominantHeightFromAgeAndSiteIndex(
							speciesAge, sp0.getSiteIndex(), sp0.getYearsToBreastHeight(), sp0.getSiteCurve()
					);
					dominantHeight = height == null ? Vdyp7Constants.EMPTY_DECIMAL : height;
				}
			}
		}

		return layerYields.withSpeciesAgeAndDominantHeight(speciesAge, dominantHeight);
	}

	/**
	 * Get Layer Yields for a VdypLayer, this sums the yields for all species at their reporting level (which may vary
	 * between species)
	 *
	 * @param rowContext   - the row for which yeilds are being processed
	 * @param calendarYear - the year for which yields are being processed
	 * @param projectedSp0 - the primary species of the layer for species specific data
	 * @param entity       - the layer that is having yields calculated
	 * @return layer yields as a summation of species yields at the reporting level for the species
	 * @throws StandYieldCalculationException if the layer or primary species is null
	 */
	LayerYields getYields(YieldTableRowContext rowContext, int calendarYear, VdypSpecies projectedSp0, VdypLayer entity)
			throws StandYieldCalculationException {
		if (entity == null) {
			throw standYieldCalculationException(
					rowContext, new IllegalArgumentException("Cannot calculate yields with a null primary Species")
			);
		}
		LayerYields specYields = getSpeciesYieldData(rowContext, projectedSp0);

		// do a summation based on species utilization levels
		double treesPerHectare = 0.0;
		double wholeStemVolume = 0.0;
		double closeUtilizationVolume = 0.0;
		double cuVolumeLessDecay = 0.0;
		double cuVolumeLessDecayWastage = 0.0;
		double cuVolumeLessDecayWastageBreakage = 0.0;
		double basalArea = 0.0;
		var basalArea75cmPlus = UtilizationClassSet._7_5.sumOf(entity.getBaseAreaByUtilization());
		var basalArea125cmPlus = UtilizationClassSet._12_5.sumOf(entity.getBaseAreaByUtilization());

		for (VdypSpecies spec : entity.getOrderedSpecies()) {
			var specUcReportingLevel = context.getParams().getUtils().get(SP0Name.forText(spec.getGenus()));
			treesPerHectare += specUcReportingLevel.sumOf(spec.getTreesPerHectareByUtilization());
			wholeStemVolume += specUcReportingLevel.sumOf(spec.getWholeStemVolumeByUtilization());
			closeUtilizationVolume += specUcReportingLevel.sumOf(spec.getCloseUtilizationVolumeByUtilization());
			cuVolumeLessDecay += specUcReportingLevel.sumOf(spec.getCloseUtilizationVolumeNetOfDecayByUtilization());
			cuVolumeLessDecayWastage += specUcReportingLevel
					.sumOf(spec.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization());
			cuVolumeLessDecayWastageBreakage += specUcReportingLevel
					.sumOf(spec.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization());
			basalArea += specUcReportingLevel.sumOf(spec.getBaseAreaByUtilization());
		}

		double diameter = getYieldDiameter(basalArea, treesPerHectare);

		double loreyHeight = entity.getLoreyHeightByUtilization().get(UtilizationClass.ALL);

		// TODO VDYP-903 Uncomment this to improve calculation of Lorey height when there are a large proportion of
		// trees between 4.0 and 7.5 cm
		/*
		 * if (ucReportingLevel == UtilizationClassSet._4_0 ) { loreyHeight =
		 * ComputationMethods.computeLoreyHeightWithSmallClass(entity); }
		 */

		return new LayerYields(
				true, specYields.isDominantSp0(), specYields.sp0Name(), calendarYear, specYields.speciesAge(),
				specYields.dominantHeight(), loreyHeight, specYields.siteIndex(), diameter, treesPerHectare,
				wholeStemVolume, closeUtilizationVolume, cuVolumeLessDecay, cuVolumeLessDecayWastage,
				cuVolumeLessDecayWastageBreakage, basalArea, basalArea75cmPlus, basalArea125cmPlus,
				specYields.reportedStandPercent(), specYields.siteIndexCurve()
		);
	}

	/**
	 * Get the yields for a specific species in a layer, generally used to get the yield for a secondary dominant height
	 *
	 * @param rowContext   - the row the yields are being caluclated for
	 * @param calendarYear the calendar year the yields are being calculated for
	 * @param projectedSp0 - the species the yields are being calculated for
	 * @return - the yieldss as a summation for the species utilization class passed in in projection parameters
	 * @throws StandYieldCalculationException if the species is null
	 */
	LayerYields getYields(YieldTableRowContext rowContext, int calendarYear, VdypSpecies projectedSp0)
			throws StandYieldCalculationException {
		LayerYields specYields = getSpeciesYieldData(rowContext, projectedSp0);
		UtilizationClassSet ucReportingLevel = context.getParams().getUtils()
				.get(SP0Name.forText(projectedSp0.getGenus()));
		// I accept that this could be simplified, the lift hardly seems worth the effort
		double treesPerHectare = ucReportingLevel.sumOf(projectedSp0.getTreesPerHectareByUtilization());
		double wholeStemVolume = ucReportingLevel.sumOf(projectedSp0.getWholeStemVolumeByUtilization());
		double closeUtilizationVolume = ucReportingLevel.sumOf(projectedSp0.getCloseUtilizationVolumeByUtilization());
		double cuVolumeLessDecay = ucReportingLevel
				.sumOf(projectedSp0.getCloseUtilizationVolumeNetOfDecayByUtilization());
		double cuVolumeLessDecayWastage = ucReportingLevel
				.sumOf(projectedSp0.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization());
		double cuVolumeLessDecayWastageBreakage = ucReportingLevel
				.sumOf(projectedSp0.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization());

		double basalArea = ucReportingLevel.sumOf(projectedSp0.getBaseAreaByUtilization());

		var basalArea75cmPlus = UtilizationClassSet._7_5.sumOf(projectedSp0.getBaseAreaByUtilization());
		var basalArea125cmPlus = UtilizationClassSet._12_5.sumOf(projectedSp0.getBaseAreaByUtilization());

		double diameter = getYieldDiameter(basalArea, treesPerHectare);

		double loreyHeight = projectedSp0.getLoreyHeightByUtilization().get(UtilizationClass.ALL);

		return new LayerYields(
				true, specYields.isDominantSp0(), specYields.sp0Name(), calendarYear, specYields.speciesAge(),
				specYields.dominantHeight(), loreyHeight, specYields.siteIndex(), diameter, treesPerHectare,
				wholeStemVolume, closeUtilizationVolume, cuVolumeLessDecay, cuVolumeLessDecayWastage,
				cuVolumeLessDecayWastageBreakage, basalArea, basalArea75cmPlus, basalArea125cmPlus,
				specYields.reportedStandPercent(), specYields.siteIndexCurve()
		);
	}

	/**
	 * Get A partial LayerYields record populated only with the values pulled from the species shared code between Layer
	 * and Species
	 *
	 * @param rowContext   - the row context from which to throw an exception if there is an issse
	 * @param projectedSp0 - the species for which the values will be pulled
	 * @return partial LayerYields record
	 * @throws StandYieldCalculationException if species pass in is null
	 */
	LayerYields getSpeciesYieldData(YieldTableRowContext rowContext, VdypSpecies projectedSp0)
			throws StandYieldCalculationException {
		if (projectedSp0 == null) {
			throw standYieldCalculationException(
					rowContext, new IllegalArgumentException("Cannot calculate yields with a null primary Species")
			);
		}
		double totalAge = Vdyp7Constants.EMPTY_DECIMAL;
		double dominantHeight = Vdyp7Constants.EMPTY_DECIMAL;
		double siteIndex = Vdyp7Constants.EMPTY_DECIMAL;
		int siteCurve = Vdyp7Constants.EMPTY_INT;
		boolean isDominantSpecies = projectedSp0.getIsPrimary();

		if (projectedSp0.getSite().isPresent()) {
			var site = projectedSp0.getSite().get();

			totalAge = site.getAgeTotal().map(Float::doubleValue).orElse(Vdyp7Constants.EMPTY_DECIMAL);
			dominantHeight = site.getHeight().map(Float::doubleValue).orElse(Vdyp7Constants.EMPTY_DECIMAL);
			siteIndex = site.getSiteIndex().map(Float::doubleValue).orElse(Vdyp7Constants.EMPTY_DECIMAL);
			siteCurve = site.getSiteCurveNumber().orElse(Vdyp7Constants.EMPTY_INT);

		}
		var reportedStandPercent = projectedSp0.getPercentGenus();

		return new LayerYields(
				true, isDominantSpecies, projectedSp0.getGenus(), 0, totalAge, dominantHeight, 0, siteIndex, 0, 0, 0, 0,
				0, 0, 0, 0, 0, 0, reportedStandPercent, siteCurve
		);
	}

	/**
	 * Get the Diameter for the yield table row based on basal area and diameter
	 *
	 * @param basalArea       - the row basal area for the entity
	 * @param treesPerHectare t the row trees per hectare for the entity
	 * @return the diameter for the row
	 */
	private double getYieldDiameter(double basalArea, double treesPerHectare) {
		double diameter;
		if (basalArea > 0 && treesPerHectare > 0) {
			diameter = BaseAreaTreeDensityDiameter.quadMeanDiameter(basalArea, treesPerHectare);
		} else {
			diameter = Vdyp7Constants.EMPTY_DECIMAL;
		}
		return diameter;
	}

	private LayerType getLayerType(ProjectionTypeCode projectionType) {

		LayerType layerType;
		switch (projectionType) {
		case VETERAN:
			layerType = LayerType.PRIMARY;
			break;
		case DEAD:
		case PRIMARY:
		case REGENERATION:
		case RESIDUAL:
			layerType = LayerType.PRIMARY;
			break;
		case DO_NOT_PROJECT:
		case UNKNOWN:
			layerType = null;
			break;
		default:
			throw new IllegalStateException("Unknown projection type " + projectionType);
		}

		return layerType;
	}

	private int getCalendarYear(Layer layer, int ageToRequest) throws StandYieldCalculationException {

		var projectionType = layer.getAssignedProjectionType();

		// Determine the age to use based on the Projection Type.
		//
		// Dead Layers:
		// If we happen to be requesting information for the dead layer,
		// clamp the age of the request so that it does not exceed the
		// age at death since the projection ended at the year of death.
		//
		// This implies that all yield curves flatten at year of death.
		//
		// Vet Layers:
		// Vet layers are clamped to Reference Year/Age. This implies that
		// a vet layer has a flat yield curve.

		Double ageToUse = Double.valueOf(ageToRequest);

		switch (projectionType) {
		case DEAD: {
			if (layer.getAgeAtDeath() != null && ageToRequest > layer.getAgeAtDeath()) {
				ageToUse = layer.getAgeAtDeath();
				logger.debug("{}: dead layer, so clamping requested age to use to {}", layer, ageToUse);
			}
			break;
		}

		case VETERAN: {
			Integer referenceYear = layer.getPolygon().getReferenceYear();
			ageToUse = layer.determineLayerAgeAtYear(referenceYear);

			logger.debug("{}: veteran layer, so clamping requested age to use to reference age of {}", layer, ageToUse);
			break;
		}

		default:
			// use the requested age
			break;
		}

		Integer calendarYear = null;
		if (ageToUse != null) {
			calendarYear = layer.determineYearAtAge(ageToUse);
		}
		if (calendarYear == null || calendarYear < 0) {
			throw new StandYieldCalculationException(
					layer.getPolygon().getFeatureId(), layer.getLayerId(), StandYieldMessageKind.YEAR_OUT_OF_RANGE,
					calendarYear
			);
		}

		return calendarYear;
	}

	private static Double computeDiameter(Double treesPerHectare, Double basalArea) {
		if (treesPerHectare != null && treesPerHectare < 1.0e6 && basalArea != null && basalArea < 1.0e6) {
			return Math.sqrt(basalArea / treesPerHectare / Vdyp7Constants.PI_40K);
		} else {
			return null;
		}
	}

	public InputStream getAsStream() {
		try {
			return new FileInputStream(yieldTableFilePath.toFile());
		} catch (FileNotFoundException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void close() {
		Utils.close(writer, "YieldTable.writer");
		writer = null;
	}
}
