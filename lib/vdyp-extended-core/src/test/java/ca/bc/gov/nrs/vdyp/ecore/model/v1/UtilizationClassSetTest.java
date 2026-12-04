package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.OVER225;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.SMALL;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U125TO175;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U175TO225;
import static ca.bc.gov.nrs.vdyp.model.UtilizationClass.U75TO125;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.UtilizationVector;

class UtilizationClassSetTest {

	/** 2^24: the smallest float at which adding 1.0f is lost to rounding. */
	private static final float TWO_TO_24 = 16777216f;

	private static List<UtilizationClass> iterationOrder(UtilizationClassSet set) {
		return new ArrayList<>(set.getUtilizationClassSet());
	}

	@Test
	void testIterationOrderIsAscendingDiameter() {
		assertThat(iterationOrder(UtilizationClassSet.EXCL), empty());
		assertThat(iterationOrder(UtilizationClassSet._4_0), contains(SMALL, U75TO125, U125TO175, U175TO225, OVER225));
		assertThat(iterationOrder(UtilizationClassSet._7_5), contains(U75TO125, U125TO175, U175TO225, OVER225));
		assertThat(iterationOrder(UtilizationClassSet._12_5), contains(U125TO175, U175TO225, OVER225));
		assertThat(iterationOrder(UtilizationClassSet._17_5), contains(U175TO225, OVER225));
		assertThat(iterationOrder(UtilizationClassSet._22_5), contains(OVER225));
	}

	@Test
	void testSumOfIsFloatInAscendingOrder() {
		// Summed in float from the smallest class up, as VDYP7 does: (2^24 + 1) + 1 rounds back to 2^24 at each
		// step. Any order that adds the two 1s together first, or a sum in double, gives 2^24 + 2 instead.
		var v = new UtilizationVector(TWO_TO_24, 0f, 1f, 1f, 0f, 0f);
		assertThat(UtilizationClassSet._4_0.sumOf(v), is((double) TWO_TO_24));

		v = new UtilizationVector(0f, 0f, TWO_TO_24, 1f, 1f, 0f);
		assertThat(UtilizationClassSet._7_5.sumOf(v), is((double) TWO_TO_24));

		v = new UtilizationVector(0f, 0f, 0f, TWO_TO_24, 1f, 1f);
		assertThat(UtilizationClassSet._12_5.sumOf(v), is((double) TWO_TO_24));

		// with the large value last, the 1s are added first and survive
		v = new UtilizationVector(1f, 0f, 1f, 0f, 0f, TWO_TO_24);
		assertThat(UtilizationClassSet._4_0.sumOf(v), is((double) (TWO_TO_24 + 2f)));
	}

	@Test
	void testSumOfExcludesUnselectedClasses() {
		var v = new UtilizationVector(1f, 1000f, 2f, 4f, 8f, 16f);
		assertThat(UtilizationClassSet._4_0.sumOf(v), is(31.0));
		assertThat(UtilizationClassSet._7_5.sumOf(v), is(30.0));
		assertThat(UtilizationClassSet._12_5.sumOf(v), is(28.0));
		assertThat(UtilizationClassSet._17_5.sumOf(v), is(24.0));
		assertThat(UtilizationClassSet._22_5.sumOf(v), is(16.0));
	}

	@Test
	void testSumOfExclThrows() {
		var v = new UtilizationVector(1f, 1f, 1f, 1f, 1f, 1f);
		assertThrows(NoSuchElementException.class, () -> UtilizationClassSet.EXCL.sumOf(v));
	}
}
