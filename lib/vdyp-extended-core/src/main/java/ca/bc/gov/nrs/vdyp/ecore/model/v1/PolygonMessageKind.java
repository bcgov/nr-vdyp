package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import java.util.List;

public enum PolygonMessageKind {
	ASSIGNING_ESTIMATED_SITE_INDEX(
			"directly assigning estimated site index of {0} to species \"{1}\" and recomputing input height"
	), //
	BAD_STAND_DEFINITION("stand definition insufficient for FIPSTART Processing"), //
	BREAST_HEIGHT_AGE_TOO_YOUNG("breast height age too young to generate a stand description. {0} return code: {1}"), //
	LAYER_HEIGHT_TOO_LOW(
			"primary layer height was too short to generate a stand description. VDYP7CORE return code: {0} {1}"
	), //
	COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER(
			"starting values for basal area copied over for QA and alternative model used for layer"
	), //
	COPIED_TPH_FROM_SUPPLIED_LAYER(
			"starting values for trees-per-hectare copied over for QA and alternative model used for layer"
	), //
	DUPLICATE_SPECIES("species \"{0}\" appears more than once in the layer definition"),
	ESTIMATE_APPLIED_FROM_OTHER_SPECIES("estimated site index applied from older species {0} to younger species {1}"), //
	ESTIMATED_SI_UNAVAILABLE(
			"Estimated site index required but unavailable for species \"{0}\" at age {1}. Site index computed directly from age and height"
	), //
	GENERIC_FIPSTART_ERROR("an error occurred processing the FIPSTART model: {0}"), //
	GENERIC_VRISTART_ERROR("an error occurred processing the VRISTART model: {0}"), //
	INCONSISTENT_SITE_INFO("species definitions for species \"{0}\" have inconsistent site information"),
	LAYER_DETAILS_MISSING(
			"VRISTART reported that basal area or trees-per-hectare was not supplied or quad-mean-diameter"
					+ " is less than 7.5 cm. Projected volumes will be suppressed."
	),
	LAYER_NOT_COMPLETELY_DEFINED(
			"layer is not completely, or is not consistently, defined; projection of layer disabled"
	), //
	VRI_INVENTORY_STANDARD_VALUE_MISSING(
			"VRI Inventory Standard but {0} area value missing on {1} layer; will be estimated"
	), //
	LAYER_NOT_PROJECTED("both FORWARD and BACK not executed. A yield table will not be produced for this layer"), //
	POLYGON_AGE_RANGE_UNKNOWN(
			"unable to determine the age range of the projection because the age of the primary layer is unknown."
					+ " Polygon not projected and no yield tables will be produced."
	), //
	LAYER_PERCENTAGES_TOO_INACCURATE(
			"total percent is different from 100% by more than 1%; can''t project (percent = {0})"
	), //
	LAYER_STOCKABILITY_EXCEEDS_POLYGON_STOCKABILITY(
			"the stockability percentage \"{0}\" of layer exceeds that of the polygon \"{1}\""
	), //
	LOW_SITE("primary layer height was too short to generate a stand description. FIPSTART return code: {0}"), //
	LOW_SITE_INDEX_WARNING(
			"very low or null site index {0} for species \"{1}\". {2} set to species {2} value prior to projection", 1
	), //
	LOW_SITE_INDEX_WARNING_2("very low site index {0}. Site index not calculated"),
	LOW_SITE_INDEX_WARNING_3("site index could not be calculated"),
	NO_CC(
			"Crown Closure was not supplied and there is no leading species from which it can be"
					+ " determined. Disabling projection of layer"
	), //
	NO_PRIMARY_LAYER_SUPPLIED("no primary layer supplied in the input; choosing layer \"{0}\""), //
	PRIMARY_LAYER_NOT_FOUND("Unable to locate a Primary Layer. Perhaps the Layer 1 attribute is blank or missing."), //
	OTHER_VEGETATION_COVERAGE_EXCEEDS_100(
			"other vegetation coverage percentages, in total, exceed 100%; ignoring the coverage supplied for {0}"
	), //
	NO_VIABLE_STAND_DESCRIPTION("stand description not possible after 80 years of projection. {0} return code: {1}"), //
	MISSING_YEARS_TO_BREAST_HEIGHT("species missing years-to-breast-height value."), //
	NO_LEADING_SPECIES("no leading site species could be found"), //
	NO_YIELD_TABLE_FOR_DEAD_LAYER("suppressing CFS Biomass output for dead layer. No yield table will be produced."), //
	NO_YIELD_TABLE_FOR_UNSELECTED_LAYER(
			"Layer ''{0}'' is not the Primary, Veteran or a Targeted Layer. Yield Table will not be produced."
	), //
	NO_PROJECTED_DATA("projected data for {0} was not generated at stand age {1} (Calendar year {2,number,#})", 0), //
	NO_PROJECTED_DATA_NO_YEAR("projected data for {0} was not generated at stand age {1}", 0), //
	SPECIES_TOO_SHORT("Height \"{0}\" at stand age \"{1}\" is too short to generate yields for species \"{2}\"", 2), //
	POLYGON_ALREADY_HAS_RANK_ONE_LAYER(
			"Polygon {0,number,#}: Rank ''1'' Layer was already encountered (Layer: ''{1}'')"
	), //
	PREDICATED_BASAL_AREA_TOO_SMALL("predicted basal area too small to be used. {0} return code: {1}"), //
	REASSIGNED_HEIGHT("based on estimated site index of {0}, recomputed input height at age {1} to be {2}"), //
	UNRECOGNIZED_GROWTH_MODEL("attempt to process an unrecognized growth model {0}"), //
	USING_DEFAULT_CC("CC was not supplied. Using a default CC of {0}% for this (leading) species ({1})"),
	CFS_BIO_NOT_ALL_PROP_CALCULATED(
			"Not all CFS Biomass Proportions could be calculated. Proportions: Stemwood: {0}, Bark: {1}, Branches: {2}, Foliage: {3}"
	), //
	CFS_BIO_PROP_DO_NOT_SUM_TO_ONE("CFS Biomass Proportions sum to {0} not 1.0."), //
	CANNOT_PROJECT_BEYOND_MAX("Unable to Project Stand forward beyond \"{0}\" years from stand reference age."), //
	CANNOT_PROJECT_BACK_BEYOND_MAX("Unable to Project Stand backward beyond \"{0}\" years from stand reference age."), //
	ERROR_PROJECTING_FORWARD(
			"Unable to Project Stand over age range: \"{1,number,####}\" to \"{2,number,####}\". Forward Exception: {0}"
	), //
	ERROR_PROJECTING_BACK(
			"Unable to Project Stand over age range: \"{1,number,####}\" to \"{2,number,####}\". Back Exception: {0}"
	), //
	VETERAN_LAYER_NO_SPECIES(
			"Layer \"{0}\" was identified as the Veteran Layer but contains no species. No vet layer will be used."
	), //
	LAYER_NON_FOREST_DESC("Unable to project layer due to Non-Forest Descriptor: \"{0}\""), //
	SECONDARY_SPECIES_SUPRESSED(
			"Secondary species group {0} w/height {1} and age {2} suppressed next to tall leading species group"
	), //
	ERROR_RUNNING_APPLICATION("Error in {0} when {1}: {2}"), //
	;

	public enum Category {
		ERROR, WARNING, INFO
	};

	public final String template;
	private final List<Integer> deduplicationArgumentIndexes;

	PolygonMessageKind(String template, Integer... deduplicationArgumentIndexes) {
		this.template = template;
		this.deduplicationArgumentIndexes = List.of(deduplicationArgumentIndexes);
	}

	/** Argument indexes compared in addition to the kind when checking for duplicate messages. */
	public List<Integer> getDeduplicationArgumentIndexes() {
		return deduplicationArgumentIndexes;
	}

	public String getTemplate() {
		return template;
	}
}
