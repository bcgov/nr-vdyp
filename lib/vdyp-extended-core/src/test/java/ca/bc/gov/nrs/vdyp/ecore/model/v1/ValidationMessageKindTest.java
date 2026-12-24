package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ValidationMessageKindTest {

	private static Arguments message(ValidationMessageKind kind, String expected, Object... args) {
		return Arguments.of(kind, expected, args);
	}

	static Stream<Arguments> messages() {
		return Stream.of(
				message(ValidationMessageKind.GENERIC, "anything", "anything"),
				message(
						ValidationMessageKind.AGE_RANGES_IGNORED_WHEN_DCSV_OUTPUT,
						"Age range yield table parameters are ignored when DCSV output format is requested"
				),
				message(
						ValidationMessageKind.CANNOT_SPECIFY_BOTH_CFS_AND_MOF_BIOMASS_OUTPUT,
						"MoF and CFS Biomass output cannot be selected at the same time"
				),
				message(
						ValidationMessageKind.CANNOT_SPECIFY_BOTH_CFS_BIOMASS_AND_EITHER_MOF_OPTIONS,
						"For CSV Yield Table of CFS Biomass, MoF Biomass may not also be selected"
				),
				message(
						ValidationMessageKind.DUPLICATE_LAYER_SUPPLIED,
						"Polygon 1: Layer \"2\" has already been supplied", "1", "2"
				),
				message(
						ValidationMessageKind.EXPECTED_STREAMS_NOT_SUPPLIED,
						"The following input file types were not supplied: Layer", "Layer"
				),
				message(
						ValidationMessageKind.INTEGER_VALUE_TOO_HIGH,
						"Field \"ageStart\"'s value \"501\" is above the maximum value \"500\"", "501", "ageStart", 500
				),
				message(
						ValidationMessageKind.INTEGER_VALUE_TOO_LOW,
						"Field \"ageStart\"'s value \"-1\" is below the minimum value \"0\"", "-1", "ageStart", 0
				),
				message(
						ValidationMessageKind.INVALID_CFS_BIOMASS_OUTPUT_FORMAT,
						"CFS Biomass output is only supported for A, B, and C output formats", "A", "B", "C"
				),
				message(
						ValidationMessageKind.INVALID_CODE,
						"Polygon 1: field \"BEC\" value \"X\" is not a recognized value for this code", "1", "BEC", "X"
				),
				message(
						ValidationMessageKind.INVALID_METADATA_TO_OUTPUT_VALUE,
						"X is not a recognized metadata-to-output value", "X"
				),
				message(
						ValidationMessageKind.INVALID_PROCESS_FREQUENCY_VALUE,
						"X is not a recognized progress-frequency value", "X"
				),
				message(
						ValidationMessageKind.INVALID_INTEGER_VALUE,
						"Field \"ageStart\"'s value \"X\" is not an integer", "X", "ageStart"
				),
				message(
						ValidationMessageKind.MISMATCHED_INPUT_OUTPUT_TYPES,
						"DCSV output format can be selected when, and only when, the input format is DCSV"
				), message(ValidationMessageKind.MISSING_BEC_ZONE, "Polygon 1: BEC Zone was not supplied", "1"),
				message(
						ValidationMessageKind.MISSING_END_CRITERIA,
						"At least one of \"ageEnd\" or \"yearEnd\" must be given"
				),
				message(
						ValidationMessageKind.MISSING_LAYER_CODE,
						"Polygon 1: layer with VDYP7 layer code \"P\" is missing the required layer level code", "1",
						"P"
				),
				message(
						ValidationMessageKind.MISSING_SPECIES_NAME,
						"Polygon 1: layer with id \"2\", species #3, is missing a name", "1", "2", 3
				),
				message(
						ValidationMessageKind.MISSING_START_CRITERIA,
						"At least one of \"ageStart\" or \"yearStart\" must be given"
				),
				message(
						ValidationMessageKind.MUST_BE_EXACTLY_ONE_FORCE_PARAM_WHEN_DCSV_OUTPUT,
						"Exactly one of \"A\", \"B\" and \"C\" must be specified with the DCSV Output Format", "A", "B",
						"C"
				),
				message(
						ValidationMessageKind.NO_LEADING_SPECIES, "Layer 1: no leading site species could be found", "1"
				),
				message(
						ValidationMessageKind.NON_VEGETATION_COVERAGE_PERCENTAGES_EXCEED_100,
						"Polygon 1: non-vegetation coverage percentages, in total, exceed 100%", "1"
				),
				message(
						ValidationMessageKind.NOT_A_NUMBER, "Polygon 1: field \"Age\" value \"X\" is not a number", "1",
						"Age", "X"
				),
				message(
						ValidationMessageKind.NUMBER_OUT_OF_RANGE,
						"Polygon 1: field \"Height\" value \"150.5\" is either not a number or out of range. Must be between 0 and 150, inclusive",
						"1", "Height", 150.5, 0.0, 150.0
				),
				message(
						ValidationMessageKind.PERCENTAGES_INCREASING,
						"Polygon 1 Layer 2: percent 60 at index 3 is larger than a preceding percentage", "1", "2",
						60.0, 3
				),
				message(
						ValidationMessageKind.PRIMARY_LAYER_NOT_FOUND,
						"Polygon 1: no primary layer found for any projection type", "1"
				),
				message(
						ValidationMessageKind.STOCKABILITY_DEFAULT_NOT_CALCULABLE,
						"Polygon 1: percent stockable was not supplied (blank or 0) and a default cannot be calculated because cover type \"T\" has no cover percent",
						"1", "T"
				),
				message(
						ValidationMessageKind.UNEXPECTED_STREAMS_SUPPLIED,
						"The following input file types were supplied, but not expected: Layer", "Layer"
				),
				message(
						ValidationMessageKind.UNRECOGNIZED_COMBINE_AGE_YEAR_RANGE_OPTION,
						"X is not a recognized combine-year-age-range value", "X"
				),
				message(
						ValidationMessageKind.UNSUPPORTED_COMBINE_AGE_YEAR_RANGE_OPTION,
						"only the INTERSECT combine-year-age-range option is supported"
				), message(ValidationMessageKind.UNRECOGNIZED_DEBUG_OPTION, "X is not a recognized debug option", "X"),
				message(
						ValidationMessageKind.UNRECOGNIZED_EXECUTION_OPTION, "X is not a recognized execution option",
						"X"
				),
				message(
						ValidationMessageKind.UNRECOGNIZED_INVENTORY_STANDARD_CODE,
						"Polygon 1: Invalid Inventory Standard code X provided", "1", "X"
				),
				message(ValidationMessageKind.UNRECOGNIZED_OUTPUT_FORMAT, "X is not a recognized output format", "X"),
				message(
						ValidationMessageKind.UNRECOGNIZED_SPECIES,
						"Polygon 1: layer with id \"2\" contains an unrecognized species code \"X\"", "1", "2", "X"
				),
				message(
						ValidationMessageKind.UNRECOGNIZED_SPECIES_GROUP_NAME,
						"Species group name \"X\" is not a known species group", "X"
				),
				message(
						ValidationMessageKind.UNRECOGNIZED_UTILIZATION_CLASS_NAME,
						"For species \"FD\", the associated reporting utilization level is invalid: \"X\"", "X", "FD"
				)
		);
	}

	private static String render(ValidationMessageKind kind, Object... args) {
		return new ValidationMessage(kind, args).getMessage();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("messages")
	void testMessageText(ValidationMessageKind kind, String expected, Object[] args) {
		assertThat(render(kind, args), is(expected));
	}

	@Test
	void testEveryConstantIsCovered() {
		assertThat(
				messages().map(a -> a.get()[0]).toList(), containsInAnyOrder((Object[]) ValidationMessageKind.values())
		);
	}

	/** The API returns the arguments, so removing the grouping comma from a year must not change their type. */
	@Test
	void testYearLimitIsNotGrouped() {
		var message = new ValidationMessage(ValidationMessageKind.INTEGER_VALUE_TOO_LOW, "1399", "yearStart", 1400);

		assertThat(
				message.getMessage(), is("Field \"yearStart\"'s value \"1399\" is below the minimum value \"1400\"")
		);
		assertThat(message.getArgs()[2], is(1400));
	}
}
