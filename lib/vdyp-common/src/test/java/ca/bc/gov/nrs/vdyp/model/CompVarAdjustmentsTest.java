package ca.bc.gov.nrs.vdyp.model;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CompVarAdjustmentsTest {

	@Test
	void testInvalidCombinationIsNamedInMessage() {
		var unit = new CompVarAdjustments();

		var ex = assertThrows(
				IllegalArgumentException.class,
				() -> unit.getValue(UtilizationClass.ALL, UtilizationClassVariable.BASAL_AREA)
		);

		assertThat(
				ex.getMessage(),
				is(
						"getValue(ALL, BASAL_AREA) - combination of UtilizationClass and UtilizationClassVariable is invalid"
				)
		);
	}
}
