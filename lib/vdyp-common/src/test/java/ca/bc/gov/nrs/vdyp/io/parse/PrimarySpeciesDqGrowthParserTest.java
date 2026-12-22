package ca.bc.gov.nrs.vdyp.io.parse;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.common.ControlKey;
import ca.bc.gov.nrs.vdyp.io.parse.coe.PrimarySpeciesDqGrowthParser;
import ca.bc.gov.nrs.vdyp.io.parse.common.ResourceParseLineException;
import ca.bc.gov.nrs.vdyp.model.ModelCoefficients;
import ca.bc.gov.nrs.vdyp.test.TestUtils;

public class PrimarySpeciesDqGrowthParserTest {

	@Test
	void testParseSimple() {

		var parser = new PrimarySpeciesDqGrowthParser();

		Map<String, Object> controlMap = new HashMap<>();

		TestUtils.populateControlMapFromResource(controlMap, parser, "DQSP05.COE");

		@SuppressWarnings("unchecked")
		Map<Integer, ModelCoefficients> m = (Map<Integer, ModelCoefficients>) controlMap
				.get(ControlKey.PRIMARY_SP_DQ_GROWTH.name());

		assertThat(m.get(1), hasProperty("model", is(9)));
		assertThat(m.get(1), hasProperty("coefficients", contains(0.008306f, -0.007918f, -0.000214f)));
		assertThat(m.get(30), hasProperty("model", is(9)));
		assertThat(m.get(30), hasProperty("coefficients", contains(0.004418f, 0.010218f, -0.000047f)));

		// Check that defaults are applied
		assertThat(m.get(27), Matchers.nullValue());
	}

	@Test
	void testGroupOutOfRangeMessage() {

		var parser = new PrimarySpeciesDqGrowthParser();

		var is = TestUtils.makeInputStream("31  9  0.008306 -0.007918 -0.000214");

		assertThat(
				assertThrows(ResourceParseLineException.class, () -> parser.parse(is, new HashMap<>())).getMessage(),
				containsString("Line 1: basal area group id 31 is out of range; expecting a value from 1 to 30")
		);
	}
}
