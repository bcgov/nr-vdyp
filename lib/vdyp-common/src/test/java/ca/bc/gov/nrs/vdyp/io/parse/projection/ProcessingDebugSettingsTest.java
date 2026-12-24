package ca.bc.gov.nrs.vdyp.io.parse.projection;

import static org.hamcrest.Matchers.is;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.model.DebugSettings;
import ca.bc.gov.nrs.vdyp.model.projection.ProcessingDebugSettings;

class ProcessingDebugSettingsTest {

	@Test
	void testNoSpecialActions() {
		ProcessingDebugSettings fs = new ProcessingDebugSettings(new Integer[] { 1, 2, 3, 4, 5, 6, 7, 8, 9 });

		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.SPECIES_DYNAMICS), is(1));
		MatcherAssert.assertThat(fs.getSpeciesDynamics(), is(ProcessingDebugSettings.SpeciesDynamics.NONE));
		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.MAX_BREAST_HEIGHT_AGE), is(2));
		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.BA_GROWTH_MODEL), is(3));
		MatcherAssert.assertThat(fs.getValue(DebugSettings.UPPER_BOUNDS_MODE), is(4));
		MatcherAssert.assertThat(fs.getValue(DebugSettings.MATH77_MESSAGE_LEVEL), is(5));
		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.DQ_GROWTH_MODEL), is(6));
		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.LOREY_HEIGHT_CHANGE_STRATEGY), is(8));
		MatcherAssert.assertThat(fs.getValue(ProcessingDebugSettings.DO_LIMIT_BA_WHEN_DQ_LIMITED), is(9));

		MatcherAssert.assertThat(fs.getFillInValues(), is(new Integer[0]));
	}

	@Test
	void testOneSpecialAction() {
		ProcessingDebugSettings fs = new ProcessingDebugSettings(
				new Integer[] { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 0 }
		);

		MatcherAssert.assertThat(fs.getFillInValues(), is(new Integer[] { 12 }));
	}

	@Test
	void testAllSpecialActions() {
		ProcessingDebugSettings fs = new ProcessingDebugSettings(
				new Integer[] { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110,
						111, 112, 113, 114 }
		);

		MatcherAssert.assertThat(
				fs.getFillInValues(),
				is(new Integer[] { 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 113, 114 })
		);
	}

	@Test
	void testAllSomeActions() {
		ProcessingDebugSettings fs = new ProcessingDebugSettings(
				new Integer[] { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 100, 101, 102, 103, 104, 105, 106, 107 }
		);

		MatcherAssert.assertThat(fs.getFillInValues(), is(new Integer[] { 100, 101, 102, 103, 104, 105, 106, 107 }));
	}

	@Test
	void testUnknownValuesUseDefaults() {
		ProcessingDebugSettings fs = new ProcessingDebugSettings(new Integer[] { 9, 0, 9, 0, 0, 9, 0, 9 });

		MatcherAssert.assertThat(fs.getSpeciesDynamics(), is(ProcessingDebugSettings.SpeciesDynamics.FULL));
		MatcherAssert.assertThat(fs.getBasalAreaGrowthModel(), is(ProcessingDebugSettings.GrowthModel.FIAT));
		MatcherAssert
				.assertThat(fs.getQuadraticMeanDiameterGrowthModel(), is(ProcessingDebugSettings.GrowthModel.FIAT));
		MatcherAssert.assertThat(
				fs.getLoreyHeightChangeStrategy(), is(ProcessingDebugSettings.LoreyHeightChangeStrategy.NORMAL)
		);
	}
}
