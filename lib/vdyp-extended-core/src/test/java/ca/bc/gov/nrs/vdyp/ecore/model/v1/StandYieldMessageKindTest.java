package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.StandYieldCalculationException;

class StandYieldMessageKindTest {

	private static Arguments message(StandYieldMessageKind kind, String expected, Object... args) {
		return Arguments.of(kind, expected, args);
	}

	static Stream<Arguments> messages() {
		return Stream.of(
				message(
						StandYieldMessageKind.AGE_OUT_OF_RANGE,
						"stand total age is not in the range 0 to 2000, inclusive", 0.0, 2000.0
				), message(StandYieldMessageKind.YEAR_OUT_OF_RANGE, "calendar year must be at least zero", -1)
		);
	}

	private static String render(StandYieldMessageKind kind, Object... args) {
		return new StandYieldCalculationException(kind, args).getMessage();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("messages")
	void testMessageText(StandYieldMessageKind kind, String expected, Object[] args) {
		assertThat(render(kind, args), is(expected));
	}

	@Test
	void testEveryConstantIsCovered() {
		assertThat(
				messages().map(a -> a.get()[0]).toList(), containsInAnyOrder((Object[]) StandYieldMessageKind.values())
		);
	}
}
