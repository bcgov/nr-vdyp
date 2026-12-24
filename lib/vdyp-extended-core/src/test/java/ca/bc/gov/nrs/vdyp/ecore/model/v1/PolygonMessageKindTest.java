package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonMessage;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;

class PolygonMessageKindTest {

	private static Arguments message(PolygonMessageKind kind, String expected, Object... args) {
		return Arguments.of(kind, expected, args);
	}

	static Stream<Arguments> messages() {
		return Stream.of(
				message(
						PolygonMessageKind.ASSIGNING_ESTIMATED_SITE_INDEX,
						"directly assigning estimated site index of 12.35 to species \"FD\" and recomputing input height",
						12.3456, "FD"
				),
				message(
						PolygonMessageKind.BAD_STAND_DEFINITION, "stand definition insufficient for FIPSTART Processing"
				),
				message(
						PolygonMessageKind.BREAST_HEIGHT_AGE_TOO_YOUNG,
						"breast height age too young to generate a stand description. FIPSTART return code: too young [-4]",
						"FIPSTART", "too young [-4]"
				),
				message(
						PolygonMessageKind.LAYER_HEIGHT_TOO_LOW,
						"primary layer height was too short to generate a stand description. VDYP7CORE return code: FIPSTART too short [-5]",
						"FIPSTART", "too short [-5]"
				),
				message(
						PolygonMessageKind.COPIED_BASAL_AREA_FROM_SUPPLIED_LAYER,
						"starting values for basal area copied over for QA and alternative model used for layer"
				),
				message(
						PolygonMessageKind.COPIED_TPH_FROM_SUPPLIED_LAYER,
						"starting values for trees-per-hectare copied over for QA and alternative model used for layer"
				),
				message(
						PolygonMessageKind.DUPLICATE_SPECIES,
						"species \"FD\" appears more than once in the layer definition", "FD"
				),
				message(
						PolygonMessageKind.ESTIMATE_APPLIED_FROM_OTHER_SPECIES,
						"estimated site index applied from older species FD to younger species PLI", "FD", "PLI"
				),
				message(
						PolygonMessageKind.ESTIMATED_SI_UNAVAILABLE,
						"Estimated site index required but unavailable for species \"FD\" at age 25. Site index computed directly from age and height",
						"FD", 25.0
				),
				message(
						PolygonMessageKind.GENERIC_FIPSTART_ERROR,
						"an error occurred processing the FIPSTART model: can't go on [-9]", "can't go on [-9]"
				),
				message(
						PolygonMessageKind.GENERIC_VRISTART_ERROR,
						"an error occurred processing the VRISTART model: can't go on [-9]", "can't go on [-9]"
				),
				message(
						PolygonMessageKind.INCONSISTENT_SITE_INFO,
						"species definitions for species \"FD\" have inconsistent site information", "FD"
				),
				message(
						PolygonMessageKind.LAYER_DETAILS_MISSING,
						"VRISTART reported that basal area or trees-per-hectare was not supplied or quad-mean-diameter is less than 7.5 cm. Projected volumes will be suppressed."
				),
				message(
						PolygonMessageKind.LAYER_NOT_COMPLETELY_DEFINED,
						"layer is not completely, or is not consistently, defined; projection of layer disabled"
				),
				message(
						PolygonMessageKind.VRI_INVENTORY_STANDARD_VALUE_MISSING,
						"VRI Inventory Standard but basal area area value missing on primary layer; will be estimated",
						"basal area", "primary"
				),
				message(
						PolygonMessageKind.LAYER_NOT_PROJECTED,
						"both FORWARD and BACK not executed. A yield table will not be produced for this layer"
				),
				message(
						PolygonMessageKind.POLYGON_AGE_RANGE_UNKNOWN,
						"unable to determine the age range of the projection because the age of the primary layer is unknown. Polygon not projected and no yield tables will be produced."
				),
				message(
						PolygonMessageKind.LAYER_PERCENTAGES_TOO_INACCURATE,
						"total percent is different from 100% by more than 1%; can't project (percent = 102.35)",
						102.3456
				),
				message(
						PolygonMessageKind.LAYER_STOCKABILITY_EXCEEDS_POLYGON_STOCKABILITY,
						"the stockability percentage \"85.5\" of layer exceeds that of the polygon \"60.5\"", 85.5, 60.5
				),
				message(
						PolygonMessageKind.LOW_SITE,
						"primary layer height was too short to generate a stand description. FIPSTART return code: too short [-5]",
						"too short [-5]"
				),
				message(
						PolygonMessageKind.LOW_SITE_INDEX_WARNING,
						"very low or null site index 1.23 for species \"FD\". Age set to species Age value prior to projection",
						1.2345, "FD", "Age"
				),
				message(
						PolygonMessageKind.LOW_SITE_INDEX_WARNING_2,
						"very low site index 1.23. Site index not calculated", 1.2345
				), message(PolygonMessageKind.LOW_SITE_INDEX_WARNING_3, "site index could not be calculated"),
				message(
						PolygonMessageKind.NO_CC,
						"Crown Closure was not supplied and there is no leading species from which it can be determined. Disabling projection of layer"
				),
				message(
						PolygonMessageKind.NO_PRIMARY_LAYER_SUPPLIED,
						"no primary layer supplied in the input; choosing layer \"2\"", "2"
				),
				message(
						PolygonMessageKind.PRIMARY_LAYER_NOT_FOUND,
						"Unable to locate a Primary Layer. Perhaps the Layer 1 attribute is blank or missing."
				),
				message(
						PolygonMessageKind.OTHER_VEGETATION_COVERAGE_EXCEEDS_100,
						"other vegetation coverage percentages, in total, exceed 100%; ignoring the coverage supplied for Herb, Shrub",
						"Herb, Shrub"
				),
				message(
						PolygonMessageKind.NO_VIABLE_STAND_DESCRIPTION,
						"stand description not possible after 80 years of projection. VRISTART return code: no growth [-14]",
						"VRISTART", "no growth [-14]"
				),
				message(
						PolygonMessageKind.MISSING_YEARS_TO_BREAST_HEIGHT,
						"species missing years-to-breast-height value."
				), message(PolygonMessageKind.NO_LEADING_SPECIES, "no leading site species could be found"),
				message(
						PolygonMessageKind.NO_YIELD_TABLE_FOR_DEAD_LAYER,
						"suppressing CFS Biomass output for dead layer. No yield table will be produced."
				),
				message(
						PolygonMessageKind.NO_YIELD_TABLE_FOR_UNSELECTED_LAYER,
						"Layer '2' is not the Primary, Veteran or a Targeted Layer. Yield Table will not be produced.",
						"2"
				),
				message(
						PolygonMessageKind.NO_PROJECTED_DATA,
						"projected data for species FD was not generated at stand age 45 (Calendar year 2024)",
						"species FD", 45, 2024
				),
				message(
						PolygonMessageKind.NO_PROJECTED_DATA_NO_YEAR,
						"projected data for the layer was not generated at stand age 45", "the layer", 45, 2024
				),
				message(
						PolygonMessageKind.SPECIES_TOO_SHORT,
						"Height \"1.3\" at stand age \"42\" is too short to generate yields for species \"FD\"", 1.2645,
						42.0, "FD"
				),
				message(
						PolygonMessageKind.POLYGON_ALREADY_HAS_RANK_ONE_LAYER,
						"Polygon 13919428: Rank '1' Layer was already encountered (Layer: '2')", 13919428L, "2"
				),
				message(
						PolygonMessageKind.PREDICATED_BASAL_AREA_TOO_SMALL,
						"predicted basal area too small to be used. VRISTART return code: too low [-13]", "VRISTART",
						"too low [-13]"
				),
				message(
						PolygonMessageKind.REASSIGNED_HEIGHT,
						"based on estimated site index of 12.35, recomputed input height at age 45 to be 10.99",
						12.3456, 45.0, 10.9876
				),
				message(
						PolygonMessageKind.UNRECOGNIZED_GROWTH_MODEL,
						"attempt to process an unrecognized growth model UNKNOWN", "UNKNOWN"
				),
				message(
						PolygonMessageKind.USING_DEFAULT_CC,
						"CC was not supplied. Using a default CC of 61.5% for this (leading) species (Coast)", 61.5,
						"Coast"
				),
				message(
						PolygonMessageKind.CFS_BIO_NOT_ALL_PROP_CALCULATED,
						"Not all CFS Biomass Proportions could be calculated. Proportions: Stemwood: 0.65, Bark: 0.12, Branches: 0.15, Foliage: 0.08",
						0.65, 0.12, 0.15, 0.08
				),
				message(
						PolygonMessageKind.CFS_BIO_PROP_DO_NOT_SUM_TO_ONE,
						"CFS Biomass Proportions sum to 0.75 not 1.0.", 0.75
				),
				message(
						PolygonMessageKind.CANNOT_PROJECT_BEYOND_MAX,
						"Unable to Project Stand forward beyond \"400\" years from stand reference age.", 400
				),
				message(
						PolygonMessageKind.CANNOT_PROJECT_BACK_BEYOND_MAX,
						"Unable to Project Stand backward beyond \"400\" years from stand reference age.", 400
				),
				message(
						PolygonMessageKind.ERROR_PROJECTING_FORWARD,
						"Unable to Project Stand over age range: \"1950\" to \"2050\". Forward Exception: 100% {0} lost",
						"100% {0} lost", 1950, 2050
				),
				message(
						PolygonMessageKind.ERROR_PROJECTING_BACK,
						"Unable to Project Stand over age range: \"1950\" to \"2050\". Back Exception: 100% {0} lost",
						"100% {0} lost", 1950, 2050
				),
				message(
						PolygonMessageKind.VETERAN_LAYER_NO_SPECIES,
						"Layer \"V\" was identified as the Veteran Layer but contains no species. No vet layer will be used.",
						"V"
				),
				message(
						PolygonMessageKind.LAYER_NON_FOREST_DESC,
						"Unable to project layer due to Non-Forest Descriptor: \"ICE\"", "ICE"
				),
				message(
						PolygonMessageKind.SECONDARY_SPECIES_SUPRESSED,
						"Secondary species group FD w/height 5.3 and age 45 suppressed next to tall leading species group",
						"FD", 5.2645, 45.0
				),
				message(
						PolygonMessageKind.ERROR_RUNNING_APPLICATION,
						"Error in VRI_START when running: java.lang.IllegalStateException: failed", "VRI_START",
						"running", new IllegalStateException("failed")
				)
		);
	}

	private static String render(PolygonMessageKind kind, Object... args) {
		var polygon = new Polygon.Builder().featureId(1).build();
		return new PolygonMessage.Builder().polygon(polygon)
				.details(ReturnCode.SUCCESS, MessageSeverityCode.WARNING, kind, args).build().getFormattedMessage();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("messages")
	void testMessageText(PolygonMessageKind kind, String expected, Object[] args) {
		assertThat(render(kind, args), is(expected));
	}

	@Test
	void testEveryConstantIsCovered() {
		assertThat(
				messages().map(a -> a.get()[0]).toList(), containsInAnyOrder((Object[]) PolygonMessageKind.values())
		);
	}

	@Test
	void testNullSiteIndex() {
		assertThat(
				render(PolygonMessageKind.LOW_SITE_INDEX_WARNING, null, "FD", "Age"),
				is(
						"very low or null site index null for species \"FD\". Age set to species Age value prior to projection"
				)
		);
	}

	@Test
	void testNullExceptionMessage() {
		assertThat(
				render(PolygonMessageKind.ERROR_PROJECTING_FORWARD, null, 1950, 2050),
				is("Unable to Project Stand over age range: \"1950\" to \"2050\". Forward Exception: null")
		);
	}
}
