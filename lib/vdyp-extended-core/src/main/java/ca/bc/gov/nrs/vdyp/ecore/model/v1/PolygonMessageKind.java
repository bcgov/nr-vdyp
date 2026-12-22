package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import java.util.List;

public enum PolygonMessageKind {
	ASSIGNING_ESTIMATED_SITE_INDEX(
			"directly assigning estimated site index of %1$.2f to species \"%2$s\" and recomputing input height"
	), //
	BAD_STAND_DEFINITION("stand definition insufficient for FIPSTART Processing"), //
	BREAST_HEIGHT_AGE_TOO_YOUNG("breast height age too young to generate a stand description. %s return code: %s"), //
	LAYER_HEIGHT_TOO_LOW(
			"primary layer height was too short to generate a stand description. VDYP7CORE return code: %s %s"
	), //
	COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER(
			"starting values for basal area copied over for QA and alternative model used for layer"
	), //
	COPIED_TPH_FROM_SUPPLIED_LAYER(
			"starting values for trees-per-hectare copied over for QA and alternative model used for layer"
	), //
	DUPLICATE_SPECIES("species \"%s\" appears more than once in the layer definition"),
	ESTIMATE_APPLIED_FROM_OTHER_SPECIES("estimated site index applied from older species %s to younger species %s"), //
	ESTIMATED_SI_UNAVAILABLE(
			"Estimated site index required but unavailable for species \"%1$s\" at age %2$.0f. Site index computed directly from age and height"
	), //
	GENERIC_FIPSTART_ERROR("an error occurred processing the FIPSTART model: %s"), //
	GENERIC_VRISTART_ERROR("an error occurred processing the VRISTART model: %s"), //
	INCONSISTENT_SITE_INFO("species definitions for species \"%s\" have inconsistent site information"),
	LAYER_DETAILS_MISSING(
			"VRISTART reported that basal area or trees-per-hectare was not supplied or quad-mean-diameter"
					+ " is less than 7.5 cm. Projected volumes will be suppressed."
	),
	LAYER_NOT_COMPLETELY_DEFINED(
			"layer is not completely, or is not consistently, defined; projection of layer disabled"
	), //
	VRI_INVENTORY_STANDARD_VALUE_MISSING(
			"VRI Inventory Standard but %s area value missing on %s layer; will be estimated"
	), //
	LAYER_NOT_PROJECTED("both FORWARD and BACK not executed. A yield table will not be produced for this layer"), //
	POLYGON_AGE_RANGE_UNKNOWN(
			"unable to determine the age range of the projection because the age of the primary layer is unknown."
					+ " Polygon not projected and no yield tables will be produced."
	), //
	LAYER_PERCENTAGES_TOO_INACCURATE(
			"total percent is different from 100%% by more than 1%%; can't project (percent = %1$.2f)"
	), //
	LAYER_STOCKABILITY_EXCEEDS_POLYGON_STOCKABILITY(
			"the stockability percentage \"%1$.1f\" of layer exceeds that of the polygon \"%2$.1f\""
	), //
	LOW_SITE("primary layer height was too short to generate a stand description. FIPSTART return code: %s"), //
	LOW_SITE_INDEX_WARNING(
			"very low or null site index %1$.2f for species \"%2$s\". %3$s set to species %3$s value prior to projection",
			1
	), //
	LOW_SITE_INDEX_WARNING_2("very low site index %1$.2f. Site index not calculated"),
	LOW_SITE_INDEX_WARNING_3("site index could not be calculated"),
	NO_CC(
			"Crown Closure was not supplied and there is no leading species from which it can be"
					+ " determined. Disabling projection of layer"
	), //
	NO_PRIMARY_LAYER_SUPPLIED("no primary layer supplied in the input; choosing layer \"%s\""), //
	PRIMARY_LAYER_NOT_FOUND("Unable to locate a Primary Layer. Perhaps the Layer 1 attribute is blank or missing."), //
	OTHER_VEGETATION_COVERAGE_EXCEEDS_100(
			"other vegetation coverage percentages, in total, exceed 100%%; ignoring the coverage supplied for %s"
	), //
	NO_VIABLE_STAND_DESCRIPTION("stand description not possible after 80 years of projection. %s return code: %s"), //
	MISSING_YEARS_TO_BREAST_HEIGHT("species missing years-to-breast-height value."), //
	NO_LEADING_SPECIES("no leading site species could be found"), //
	NO_YIELD_TABLE_FOR_DEAD_LAYER("suppressing CFS Biomass output for dead layer. No yield table will be produced."), //
	NO_YIELD_TABLE_FOR_UNSELECTED_LAYER(
			"Layer '%s' is not the Primary, Veteran or a Targeted Layer. Yield Table will not be produced."
	), //
	NO_PROJECTED_DATA("projected data for %s was not generated at stand age %s (Calendar year %d)", 0), //
	NO_PROJECTED_DATA_NO_YEAR("projected data for %s was not generated at stand age %s", 0), //
	SPECIES_TOO_SHORT(
			"Height \"%1$.1f\" at stand age \"%2$.0f\" is too short to generate yields for species \"%3$s\"", 2
	), //
	POLYGON_ALREADY_HAS_RANK_ONE_LAYER("Polygon %d: Rank '1' Layer was already encountered (Layer: '%s')"), //
	PREDICATED_BASAL_AREA_TOO_SMALL("predicted basal area too small to be used. %s return code: %s"), //
	REASSIGNED_HEIGHT("based on estimated site index of %1$.2f, recomputed input height at age %2$.0f to be %3$.2f"), //
	UNRECOGNIZED_GROWTH_MODEL("attempt to process an unrecognized growth model %s"), //
	USING_DEFAULT_CC("CC was not supplied. Using a default CC of %s%% for this (leading) species (%s)"),
	CFS_BIO_NOT_ALL_PROP_CALCULATED(
			"Not all CFS Biomass Proportions could be calculated. Proportions: Stemwood: %1$.2f, Bark: %2$.2f, Branches: %3$.2f, Foliage: %4$.2f"
	), //
	CFS_BIO_PROP_DO_NOT_SUM_TO_ONE("CFS Biomass Proportions sum to %s not 1.0."), //
	CANNOT_PROJECT_BEYOND_MAX("Unable to Project Stand forward beyond \"%d\" years from stand reference age."), //
	CANNOT_PROJECT_BACK_BEYOND_MAX("Unable to Project Stand backward beyond \"%d\" years from stand reference age."), //
	ERROR_PROJECTING_FORWARD("Unable to Project Stand over age range: \"%2$d\" to \"%3$d\". Forward Exception: %1$s"), //
	ERROR_PROJECTING_BACK("Unable to Project Stand over age range: \"%2$d\" to \"%3$d\". Back Exception: %1$s"), //
	VETERAN_LAYER_NO_SPECIES(
			"Layer \"%s\" was identified as the Veteran Layer but contains no species. No vet layer will be used."
	), //
	LAYER_NON_FOREST_DESC("Unable to project layer due to Non-Forest Descriptor: \"%s\""), //
	SECONDARY_SPECIES_SUPRESSED(
			"Secondary species group %1$s w/height %2$.1f and age %3$.0f suppressed next to tall leading species group"
	), //
	ERROR_RUNNING_APPLICATION("Error in %s when %s: %s"), //
	;

	public enum Category {
		ERROR, WARNING, INFO
	};

	/** Template in the syntax of {@link String#format} */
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

	/** @return the message with the given arguments; a null argument is shown as "null" */
	public String format(Object... args) {
		return MessageTemplate.format(template, args);
	}
}
