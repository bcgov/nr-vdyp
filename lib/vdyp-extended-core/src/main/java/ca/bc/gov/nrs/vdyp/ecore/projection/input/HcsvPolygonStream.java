package ca.bc.gov.nrs.vdyp.ecore.projection.input;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonValidationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ValidationMessage;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ValidationMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvLayerRecordBean.SpeciesDetails;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvPolygonRecordBean.OtherVegCoverDetails;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.History;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Species;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.SpeciesReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.InventoryStandard;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.OtherVegetationTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.si32.bec.BecZone;
import ca.bc.gov.nrs.vdyp.si32.bec.BecZoneMethods;
import ca.bc.gov.nrs.vdyp.si32.enumerations.SpeciesRegion;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SpeciesTable;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexAgeType;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEstimationType;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.CommonCalculatorException;

public class HcsvPolygonStream extends AbstractPolygonStream {

	private static Logger logger = LoggerFactory.getLogger(HcsvPolygonStream.class);

	private final CsvStreamIterator<HcsvPolygonRecordBean> polygonRecordIterator;
	private HcsvPolygonRecordBean nextPolygonRecord;
	private final CsvExceptionQueue polygonErrors = new CsvExceptionQueue("Polygon");
	private final CsvExceptionQueue layerErrors = new CsvExceptionQueue("Layer");

	private final CsvStreamIterator<HcsvLayerRecordBean> layerRecordIterator;
	private HcsvLayerRecordBean nextLayerRecord;

	public HcsvPolygonStream(ProjectionContext context, InputStream polygonStream, InputStream layersStream) {

		super(context);

		// Rejected rows never produce a bean. Keep them as stream results so the runner can log them,
		// including when every row is invalid or the last rows are rejected during iterator read-ahead.
		var hcsvPolygonStream = HcsvPolygonRecordBean.createHcsvPolygonStream(polygonErrors, polygonStream);
		polygonRecordIterator = new CsvStreamIterator<>(hcsvPolygonStream.iterator());
		var hcsvLayerStream = HcsvLayerRecordBean.createHcsvLayerStream(layerErrors, layersStream);
		layerRecordIterator = new CsvStreamIterator<>(hcsvLayerStream.iterator());

		advanceToFirstPolygon();
	}

	@Override
	public boolean hasNextPolygon() {
		return nextPolygonRecord != null || polygonErrors.peek() != null;
	}

	@Override
	public Polygon getNextPolygon() throws PolygonValidationException, IllegalStateException {

		var failure = polygonErrors.peek();
		if (failure != null && (nextPolygonRecord == null || failure.featureId() == null
				|| failure.featureId() <= nextPolygonRecord.getFeatureId())) {
			var messages = new ArrayList<>(polygonErrors.poll().messages());
			messages.addAll(consumeLayerErrors(failure.featureId()));
			throw new PolygonValidationException(messages);
		}

		if (nextPolygonRecord == null) {
			throw new IllegalStateException("Attempt to read past end of polygon input stream");
		}

		Polygon polygon = null;

		var messages = new ArrayList<ValidationMessage>();
		long featureId = nextPolygonRecord.getFeatureId();
		try {
			polygon = buildPolygon();
		} catch (PolygonValidationException e) {
			messages.addAll(CsvExceptionQueue.contextualMessages(e));
		} finally {
			messages.addAll(consumeLayerErrors(featureId));
			advanceToNextPolygon();
		}

		if (!messages.isEmpty()) {
			throw new PolygonValidationException(messages);
		}

		return polygon;
	}

	private List<ValidationMessage> consumeLayerErrors(Long featureId) {
		if (featureId == null) {
			return List.of();
		}
		// A rejected polygon or failed build can leave unread layers. Read them before collecting errors.
		while (nextLayerRecord != null && nextLayerRecord.getFeatureId() <= featureId) {
			advanceToNextLayer();
		}
		return layerErrors.drain(featureId);
	}

	@Override
	public List<ValidationMessage> drainRemainingValidationMessages() {
		Validate.isTrue(!hasNextPolygon(), "Polygon input must be exhausted before draining unmatched layer errors");
		while (layerRecordIterator.hasNext()) {
			layerRecordIterator.next();
		}
		nextLayerRecord = null;
		return layerErrors.drainAll();
	}

	private void advanceToFirstPolygon() {

		Validate.isTrue(
				nextPolygonRecord == null, "HcsvPolygonStream.advanceToFirstPolygon: nextPolygonRecord must be null"
		);
		Validate.isTrue(nextLayerRecord == null, "HcsvPolygonStream.nextLayerRecord: nextPolygonRecord must be null");

		if (layerRecordIterator.hasNext()) {
			nextLayerRecord = layerRecordIterator.next();
		}
		advanceToNextPolygon();
	}

	private void advanceToNextPolygon() {

		if (polygonRecordIterator.hasNext()) {
			nextPolygonRecord = polygonRecordIterator.next();

			while (nextLayerRecord != null && nextLayerRecord.getFeatureId() < nextPolygonRecord.getFeatureId()) {
				advanceToNextLayer();
			}
		} else {
			nextPolygonRecord = null;
		}
	}

	private void advanceToNextLayer() {

		if (layerRecordIterator.hasNext()) {
			nextLayerRecord = layerRecordIterator.next();
		} else {
			nextLayerRecord = null;
		}
	}

	static PolygonValidationException toPolygonValidationException(Long featureId, ValidationMessage message) {
		if (featureId != null) {
			return new PolygonValidationException(featureId, message);
		}
		return new PolygonValidationException(message);
	}

	static PolygonValidationException
			toPolygonValidationException(HcsvPolygonRecordBean polygonRecord, ValidationMessage message) {
		return toPolygonValidationException(polygonRecord != null ? polygonRecord.getFeatureId() : null, message);
	}

	/**
	 * <b>lcl_DefineNonTreeToVDYP7</b> and <b>V7Ext_AddOtherVegetationInfo</b>
	 * <p>
	 * VDYP7 adds the shrub, herb and bryoid coverages to the polygon in that order. It stops at the first one that
	 * takes the total over 100%, so that coverage and the ones after it are ignored. The polygon is still projected.
	 *
	 * @param otherVegetation the supplied coverages. The ignored ones are removed from this map.
	 * @return the types that were removed, in order
	 */
	static List<OtherVegetationTypeCode>
			removeExcessOtherVegetation(Map<OtherVegetationTypeCode, OtherVegCoverDetails> otherVegetation) {

		var ignored = new ArrayList<OtherVegetationTypeCode>();
		int total = 0;

		for (var type : List
				.of(OtherVegetationTypeCode.Shrub, OtherVegetationTypeCode.Herb, OtherVegetationTypeCode.Bryoid)) {
			var details = otherVegetation.get(type);
			if (details == null || details.otherVegCoverPercent() <= 0) {
				continue;
			}
			// Compare with the remainder, because adding a very large cover would overflow.
			if (!ignored.isEmpty() || details.otherVegCoverPercent() > 100 - total) {
				ignored.add(type);
				otherVegetation.remove(type);
			} else {
				total += details.otherVegCoverPercent();
			}
		}

		return ignored;
	}

	private Polygon buildPolygon() throws PolygonValidationException {

		Polygon polygon = null;

		try {
			var nonVegetationMap = nextPolygonRecord.getNonVegCoverDetails();
			var otherVegetationMap = nextPolygonRecord.getOtherVegCoverDetails();
			var ignoredOtherVegetation = removeExcessOtherVegetation(otherVegetationMap);

			BecZone bec = BecZoneMethods.becZoneToIndex(nextPolygonRecord.getBecZoneCode());
			Long polygonFeatureId = nextPolygonRecord.getFeatureId();

			var polygonReportingInfo = new PolygonReportingInfo.Builder().featureId(polygonFeatureId)
					.polygonNumber(nextPolygonRecord.getPolygonNumber()).mapSheet(nextPolygonRecord.getMapId())
					.mapQuad("0" /* lcl_CopyPolygonDataInfoSnapshot, line 3162 */)
					.mapSubQuad("0" /* lcl_CopyPolygonDataInfoSnapshot, line 3163 */)
					.nonProdDescriptor(nextPolygonRecord.getNonProductiveDescriptorCode()).district(null)
					.referenceYear(nextPolygonRecord.getReferenceYear()).build();

			var layers = new HashMap<String /* layer id */, Layer>();

			polygon = new Polygon.Builder() //
					.becZone(bec.getText()) //
					.cfsEcoZone(nextPolygonRecord.getCfsEcoZoneCode()) //
					.isCoastal(bec.getSpeciesRegion() == SpeciesRegion.COAST) //
					.district(null /* not available in HCSV input */) //
					.doAllowProjection(true) //
					.doAllowProjectionOfType(initializeProjectionMap(true)) //
					.featureId(nextPolygonRecord.getFeatureId()) //
					.inventoryStandard(InventoryStandard.getFromCode(nextPolygonRecord.getInventoryStandardCode())) //
					.mapSheet(nextPolygonRecord.getMapId()) //
					.nonProductiveDescriptor(nextPolygonRecord.getNonProductiveDescriptorCode())
					.nonVegetationTypes(nonVegetationMap) //
					.otherVegetationTypes(otherVegetationMap) //
					.percentStockable(nextPolygonRecord.getPercentStockable()) //
					.percentStockableDead(nextPolygonRecord.getPercentDead()) //
					.yieldFactor(nextPolygonRecord.getYieldFactor()) //
					.polygonNumber(nextPolygonRecord.getPolygonNumber()) //
					.referenceYear(nextPolygonRecord.getReferenceYear()) //
					.reportingInfo(polygonReportingInfo) //
					.layers(layers) //
					.build();

			if (!ignoredOtherVegetation.isEmpty()) {
				var ignoredNames = ignoredOtherVegetation.stream().map(Enum::name).collect(Collectors.joining(", "));
				polygon.addMessage(
						builder -> builder.details(
								ReturnCode.ERROR_INCONSISTENT_DATA, MessageSeverityCode.ERROR,
								PolygonMessageKind.OTHER_VEGETATION_COVERAGE_EXCEEDS_100, ignoredNames
						)
				);
			}

			int layerOrderNumber = 0;
			while (nextLayerRecord != null && nextLayerRecord.getFeatureId() == polygonFeatureId) {

				try {
					// Note that HCSV contains no history information (lcl_CopyHistoryDataIntoSnapshot)
					var history = new History.Builder().build();

					Layer layer = new Layer.Builder() //
							.polygon(polygon) //
							.assignedProjectionType(ProjectionTypeCode.UNKNOWN) //
							.layerId(nextLayerRecord.getLayerId()) //
							.basalArea(nextLayerRecord.getBasalArea()) //
							.crownClosure(nextLayerRecord.getCrownClosure()) //
							.estimatedSiteIndex(nextLayerRecord.getEstimatedSiteIndex()) //
							.estimatedSiteIndexSpecies(nextLayerRecord.getEstimatedSiteIndexSpeciesCode()) //
							.measuredUtilizationLevel(7.5 /* from lcl_CopyLayerDataIntoSnapshot, line 4596 */) //
							.nonForestDescriptor(nextLayerRecord.getNonForestDescriptorCode()) //
							.percentStockable(nextLayerRecord.getLayerStockability()) //
							.rankCode(nextLayerRecord.getForestCoverRankCode()) //
							.treesPerHectare(nextLayerRecord.getStemsPerHectare()) //
							.vdyp7LayerCode(nextLayerRecord.getTargetVdyp7LayerCode()) //
							.history(history) //
							.build();

					addLayerToPolygon(polygon, layer);

					var layerReportingInfo = new LayerReportingInfo.Builder() //
							.layer(layer) //
							.sourceLayerID(layerOrderNumber) //
							.build();

					polygonReportingInfo.getLayerReportingInfos()
							.put(layerReportingInfo.getLayerID(), layerReportingInfo);

					buildStandsAndSpecies(polygon, layer);

				} finally {
					layerOrderNumber += 1;

					advanceToNextLayer();
				}
			}

			polygon.doCompleteDefinition(context);

		} catch (Exception e) {
			if (! (e instanceof PolygonValidationException)) {
				var message = new ValidationMessage(ValidationMessageKind.GENERIC, e.getMessage());
				throw toPolygonValidationException(nextPolygonRecord, message);
			} else {
				throw e;
			}
		}

		logger.info("Successfully read polygon with feature id \"{}\"", polygon.getFeatureId());

		return polygon;
	}

	/**
	 * <code>V7Ext_AddLayer</code>
	 * <p>
	 * Add the given Layer (containing stand information) to the given Polygon.
	 *
	 * @param polygon as described
	 * @param layer   as described
	 * @throws PolygonValidationException
	 */
	private void addLayerToPolygon(Polygon polygon, Layer layer) throws PolygonValidationException {

		// The field values of layer have been validated. Now validate
		// the layer content against the containing polygon.

		logger.debug("Performing validation of layer \"{}\" in the context of polygon \"{}\"", layer, polygon);

		Layer foundLayer = polygon.findSpecificLayer(layer.getLayerId());
		if (foundLayer != null) {

			logger.error("A layer with Id '{}' has already been supplied.", layer.getLayerId());
			throw new PolygonValidationException(
					new ValidationMessage(ValidationMessageKind.DUPLICATE_LAYER_SUPPLIED, polygon, layer.getLayerId())
			);
		}

		if (layer.getPercentStockable() != null && polygon.getPercentStockable() != null
				&& layer.getPercentStockable() > polygon.getPercentStockable()) {
			polygon.addMessage(
					builder -> builder.layer(layer).details(
							ReturnCode.ERROR_INVALIDPARAMETER, MessageSeverityCode.ERROR,
							PolygonMessageKind.LAYER_STOCKABILITY_EXCEEDS_POLYGON_STOCKABILITY,
							layer.getPercentStockable(), polygon.getPercentStockable()
					)
			);
		}

		if ("1".equals(layer.getRankCode())) {
			if (polygon.getRank1Layer() != null) {
				polygon.addMessage(
						builder -> builder.layer(layer).details(
								ReturnCode.SUCCESS, MessageSeverityCode.WARNING,
								PolygonMessageKind.POLYGON_ALREADY_HAS_RANK_ONE_LAYER, polygon.getFeatureId(),
								layer.getLayerId()
						)
				);
				logger.error("Polygon {} already has a rank one layer", polygon);
			} else {
				polygon.setRank1Layer(layer);
			}
		}

		/* Check if Yields should be suppressed according to IPSCB206. */

		if (layer.getNonForestDescriptor() != null) {
			switch (polygon.getInventoryStandard()) {
			case FIP:
				if ("NSR".equals(layer.getNonForestDescriptor()) || "NC".equals(layer.getNonForestDescriptor())) {
					layer.setDoSuppressPerHAYields(true);
				} else {
					layer.setDoSuppressPerHAYields(false);
				}
				break;
			default:
				if ("NSR".equals(layer.getNonForestDescriptor())) {
					layer.setDoSuppressPerHAYields(true);
				} else {
					layer.setDoSuppressPerHAYields(false);
				}
				break;
			}
		} else {
			layer.setDoSuppressPerHAYields(false);
		}

		logger.debug(
				"Layer {}: Projected Per HA Yields will {}be suppressed because Inv Std is '{}' and Non-Forest Desc is '{}'",
				layer, layer.getDoSuppressPerHAYields() ? "" : "not ", polygon.getInventoryStandard(),
				layer.getNonForestDescriptor()
		);

		// We are going to project this layer!
		layer.setDoIncludeWithProjection(true);

		polygon.getLayers().put(layer.getLayerId(), layer);

		if (layer.getVdyp7LayerCode() != null) {

			switch (layer.getVdyp7LayerCode()) {
			case DEAD: {
				// The current layer is targeted for the Dead Stem projection type. If we don't already have a
				// targeted dead stem layer, record this layer as the targeted dead stem layer.

				if (polygon.getDeadLayer() == null) {
					polygon.assignDeadLayer(layer, null, layer.getPercentStockable());
					logger.debug("Targeting layer {} as the Dead Stem VDYP7 layer", layer);
				} else {
					logger.warn("Layer {} was already identified as the Dead Stem VDYP7 Layer", polygon.getDeadLayer());
				}
				break;
			}
			case PRIMARY: {
				// The current layer is targeted to the Primary Layer. If we don't already have a
				// targeted primary layer, record this layer as the targeted primary layer.

				if (polygon.getTargetedPrimaryLayer() == null) {
					polygon.setTargetedPrimaryLayer(layer);
					logger.debug("Targeting layer {} as the Primary VDYP7 layer", layer);
				} else {
					logger.warn(
							"Layer {} was already identified as the Primary VDYP7 Layer",
							polygon.getTargetedPrimaryLayer()
					);
				}
				break;
			}
			case REGENERATION: {
				// The current layer is targeted to the Regeneration Layer. If we don't already have a
				// targeted regeneration layer, record this layer as the targeted regeneration layer.

				if (polygon.getRegenerationLayer() == null) {
					polygon.setRegenerationLayer(layer);
					logger.debug("Targeting layer {} as the Regeneration VDYP7 layer", layer);
				} else {
					logger.warn(
							"Layer {} was already identified as the Regeneration VDYP7 Layer",
							polygon.getRegenerationLayer()
					);
				}
				break;
			}
			case RESIDUAL: {
				// The current layer is targeted to the Residual Layer. If we don't already have a
				// targeted residual layer, record this layer as the targeted residual layer.

				if (polygon.getResidualLayer() == null) {
					polygon.setResidualLayer(layer);
					logger.debug("Targeting layer {} as the Residual VDYP7 layer", layer);
				} else {
					logger.warn(
							"Layer {} was already identified as the Residual VDYP7 Layer", polygon.getResidualLayer()
					);
				}
				break;
			}
			case VETERAN: {
				// The current layer is targeted to the Veteran Layer. If we don't already have a
				// targeted veteran layer, record this layer as the targeted veteran layer.

				if (polygon.getTargetedVeteranLayer() == null) {
					polygon.setTargetedVeteranLayer(layer);
					logger.debug("Targeting layer {} as the Veteran VDYP7 layer", layer);
				} else {
					logger.warn(
							"Layer {} was already identified as the Veteran VDYP7 Layer",
							polygon.getTargetedVeteranLayer()
					);
				}
				break;
			}
			default:
				logger.debug("Ignoring targeted VDYP7 layer {} of type {}", layer, layer.getVdyp7LayerCode());
				break;
			}
		}

		logger.debug("Added layer \"{}\" to polygon \"{}\"", layer, polygon);
	}

	private void buildStandsAndSpecies(Polygon polygon, Layer layer) throws PolygonValidationException {

		logger.debug("Building stand and species components of layer \"{}\"", layer);

		var layerReportingInfo = polygon.getReportingInfo().getLayerReportingInfos().get(layer.getLayerId());

		var layerProjectionType = layer.determineProjectionType(polygon);
		logger.debug(
				"Polygon {}: characterized layer {} to be of projection type {}.", polygon, layer, layerProjectionType
		);

		var species = new ArrayList<Species>();
		var speciesReportingInfoList = new ArrayList<SpeciesReportingInfo>();

		var sp64Details = nextLayerRecord.getSpeciesDetails();
		var index = 0;
		for (var sd : sp64Details) {

			var speciesReportingInfo = new SpeciesReportingInfo.Builder() //
					.sp64Name(sd.speciesCode()) //
					.sp64Percent(sd.percent()) //
					.asSuppliedIndex(index++) //
					.build();

			speciesReportingInfoList.add(speciesReportingInfo);

			species.add(addSpeciesToLayer(layer, sd));
		}

		layerReportingInfo.setSpeciesReportingInfos(speciesReportingInfoList);
	}

	/**
	 * The ages to set on a species.
	 *
	 * @param totalAge          the total age, or null if unknown
	 * @param ageAtBreastHeight the breast height age, set only when it could not be converted to a total age
	 */
	record SuppliedAges(Double totalAge, Double ageAtBreastHeight) {
	}

	/**
	 * Returns the ages to set on the species. A breast height age is converted to a total age. If that is not possible
	 * (no site index), it is kept as the breast height age. Other ages are used as the total age.
	 *
	 * @param layer       the layer of the species
	 * @param sp64Details the species details
	 * @return the ages to set
	 */
	SuppliedAges determineSuppliedAges(Layer layer, SpeciesDetails sp64Details) {

		var suppliedAge = sp64Details.estimatedAge() == null ? null : Double.valueOf(sp64Details.estimatedAge());

		if (suppliedAge == null || !context.getParams().isBreastHeightAge(sp64Details.layerSpeciesIndex())) {
			return new SuppliedAges(suppliedAge, null);
		}

		var totalAge = convertBreastHeightAgeToTotalAge(layer, sp64Details, suppliedAge);
		if (totalAge == null) {
			return new SuppliedAges(null, suppliedAge);
		}

		return new SuppliedAges(totalAge, null);
	}

	/**
	 * Converts a breast height age to a total age using
	 * {@link SiteTool#breastHeightAgeToTotalAge(SiteIndexEquation, double, double)}. The site index used is the first
	 * one available of: the species' site index, the site index computed from height and breast height age, or the
	 * layer's estimated site index if it is for this species.
	 *
	 * @param layer             the layer of the species
	 * @param sp64Details       the species details
	 * @param ageAtBreastHeight the breast height age
	 * @return the total age, or null if it could not be computed
	 */
	private Double convertBreastHeightAgeToTotalAge(Layer layer, SpeciesDetails sp64Details, double ageAtBreastHeight) {

		var speciesCode = sp64Details.speciesCode();
		var shortName = SiteTool.getSpeciesShortName(SiteTool.getSpeciesIndex(speciesCode));
		var siteCurve = SiteTool.getSICurve(shortName, layer.getPolygon().getIsCoastal());

		var siteIndex = determineSiteIndexForBreastHeightAge(layer, sp64Details, siteCurve, ageAtBreastHeight);
		if (siteIndex == null) {
			logger.warn(
					"{}: species {} (#{}) has a supplied breast height age of {} but no site index is available to convert it to a total age",
					layer, speciesCode, sp64Details.layerSpeciesIndex(), ageAtBreastHeight
			);
			return null;
		}

		double totalAge;
		try {
			totalAge = SiteTool.breastHeightAgeToTotalAge(siteCurve, siteIndex, ageAtBreastHeight);
		} catch (CommonCalculatorException e) {
			logger.warn(
					"{}: species {} (#{}): SiteTool.breastHeightAgeToTotalAge({}, {}, {}) failed{}; unable to convert breast height age to a total age",
					layer, speciesCode, sp64Details.layerSpeciesIndex(), siteCurve, siteIndex, ageAtBreastHeight,
					e.getMessage() != null ? ": reason " + e.getMessage() : ""
			);
			return null;
		}

		if (totalAge < 0.0) {
			return null;
		}

		logger.debug(
				"{}: species {} (#{}): converted breast height age {} to total age {} (site curve {}, site index {})",
				layer, speciesCode, sp64Details.layerSpeciesIndex(), ageAtBreastHeight, totalAge, siteCurve, siteIndex
		);

		return totalAge;
	}

	private Double determineSiteIndexForBreastHeightAge(
			Layer layer, SpeciesDetails sp64Details, SiteIndexEquation siteCurve, double ageAtBreastHeight
	) {
		if (sp64Details.estimatedSiteIndex() != null && sp64Details.estimatedSiteIndex() > 0.0) {
			return sp64Details.estimatedSiteIndex();
		}

		var dominantHeight = sp64Details.estimatedHeight();
		if (dominantHeight != null && dominantHeight > 0.0) {
			try {
				var siteIndex = SiteTool.heightAndAgeToSiteIndex(
						siteCurve, ageAtBreastHeight, SiteIndexAgeType.SI_AT_BREAST, dominantHeight,
						SiteIndexEstimationType.SI_EST_ITERATE
				);
				if (siteIndex > 0.0) {
					return siteIndex;
				}
			} catch (CommonCalculatorException e) {
				logger.debug(
						"{}: species {} (#{}): SiteTool.heightAndAgeToSiteIndex({}, {}, {}, {}) failed{}", layer,
						sp64Details.speciesCode(), sp64Details.layerSpeciesIndex(), siteCurve, ageAtBreastHeight,
						SiteIndexAgeType.SI_AT_BREAST, dominantHeight,
						e.getMessage() != null ? ": reason " + e.getMessage() : ""
				);
			}
		}

		var layerSiteIndex = layer.getEstimatedSiteIndex();
		if (layerSiteIndex != null && layerSiteIndex > 0.0
				&& sp64Details.speciesCode().equals(layer.getEstimatedSiteIndexSpecies())) {
			return layerSiteIndex;
		}

		return null;
	}

	/**
	 * <code>V7Ext_AddSpeciesComponent</code>
	 * <p>
	 * Add a Species with the given details to the given layer.
	 *
	 * @param layer       the target layer
	 * @param sp64Details the details of the species to be added
	 * @return the resulting Species instance
	 * @throws PolygonValidationException when the species details contain inaccurate information
	 */
	private Species addSpeciesToLayer(Layer layer, SpeciesDetails sp64Details) throws PolygonValidationException {

		Species sp64 = null;

		var speciesCode = sp64Details.speciesCode();
		var speciesPercent = sp64Details.percent();
		var dominantHeight = sp64Details.estimatedHeight();
		var siteIndex = sp64Details.estimatedSiteIndex();

		String sp0Code = SiteTool.getSpeciesVDYP7Code(speciesCode);

		if (SiteTool.getSpeciesIndex(sp64Details.speciesCode()) == SpeciesTable.UNKNOWN_ENTRY_INDEX
				|| SiteTool.getSpeciesIndex(sp0Code) == SpeciesTable.UNKNOWN_ENTRY_INDEX) {

			ProjectionTypeCode layerProjectionType = layer.determineProjectionType(layer.getPolygon());
			layer.getPolygon().disableProjectionsOfType(layerProjectionType);

			logger.error("{}: species code {} is not recognized", layer, sp64Details.speciesCode());

			var validationMessage = new ValidationMessage(
					ValidationMessageKind.UNRECOGNIZED_SPECIES, layer.getPolygon(), layer.getLayerId(),
					sp64Details.speciesCode()
			);

			throw new PolygonValidationException(validationMessage);
		}

		var suppliedAges = determineSuppliedAges(layer, sp64Details);

		boolean isNewStand;
		var stand = layer.getSp0sByNameMap().get(sp0Code);
		if (stand != null) {
			final var reportingStand = stand;
			isNewStand = false;

			for (var possibleDuplicate : stand.getSpeciesByPercent()) {

				if (possibleDuplicate.getSpeciesCode().equals(sp64Details.speciesCode())) {
					// We have a duplicate species

					layer.getPolygon().addMessage(
							builder -> builder.stand(reportingStand).details(
									ReturnCode.ERROR_SPECIESALREADYEXISTS, MessageSeverityCode.WARNING,
									PolygonMessageKind.DUPLICATE_SPECIES, sp64Details.speciesCode()
							)
					);

					logger.warn(
							"Polygon {} Layer {}: species code {} appears more than once in the layer definition",
							layer.getPolygon(), layer, sp64Details.speciesCode()
					);

					if (!possibleDuplicate.equivalentSiteInfo(sp64Details)) {

						layer.getPolygon().addMessage(
								builder -> builder.stand(reportingStand).details(
										ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
										PolygonMessageKind.INCONSISTENT_SITE_INFO, sp64Details.speciesCode()
								)
						);

						logger.warn(
								"Polygon {} Layer {}: the site information information for at least two species with species code \"{}\" is inconsistent",
								layer.getPolygon(), layer, sp64Details.speciesCode()
						);
					}
					sp64 = possibleDuplicate;
				}
			}
		} else {

			isNewStand = true;

			// This stand is not yet defined and this species is necessarily the
			// largest percentage sp64 and therefore will be the sp0 for the layer.

			stand = new Stand.Builder() //
					.sp0Code(sp0Code) //
					.layer(layer) //
					.build();
		}

		var newSp64 = new Species.Builder() //
				.stand(stand) //
				.speciesCode(speciesCode) //
				.speciesPercent(speciesPercent) //
				.totalAge(suppliedAges.totalAge()) //
				.ageAtBreastHeight(suppliedAges.ageAtBreastHeight()) //
				.dominantHeight(dominantHeight) //
				.siteIndex(siteIndex) //
				.standSuppliedOrderIndex(stand.getSpecies().size()) //
				.build();

		if (sp64 != null) {

			// The new sp64 is a duplicate of an existing sp64. First, adjust
			// the existing sp64 to include whatever information from the new
			// sp64 it doesn't already have, and add the new sp64's percentage
			// to the total for that sp64.

			sp64.addDuplicate(newSp64);

			// The duplicate could have added details that allow undefined fields to be calculated so calculate here
			sp64.calculateUndefinedFieldValues(context);

			stand.getSpeciesGroup().addDuplicate(newSp64);
		} else {
			// The new sp64 is new to the layer.
			sp64 = newSp64;

			// If no stand exists in the layer for this sp0, add one, and make the
			// new species the species group for the stand.
			if (isNewStand) {
				Species sp0 = new Species.Builder().stand(stand) //
						.speciesCode(speciesCode) //
						.speciesPercent(0) //
						.build();
				stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
				layer.addStand(stand);
			}
			// only add sp64 to the stand if it was not a duplicate
			sp64.calculateUndefinedFieldValues(context);
			stand.addSp64(sp64);
		}

		// this is different than vdyp7 but the way we do sp0s by percent is to sort the list after the fact
		// if the holder of the duplicate that will make the ssort drag that sp64 up in the order and will skew the
		// results in the yield table
		layer.addSp64(newSp64);

		return sp64;
	}

	private <T> Map<ProjectionTypeCode, T> initializeProjectionMap(T value) {
		Map<ProjectionTypeCode, T> map = new HashMap<>();
		for (ProjectionTypeCode t : ProjectionTypeCode.values()) {
			map.put(t, value);
		}
		return map;
	}
}
