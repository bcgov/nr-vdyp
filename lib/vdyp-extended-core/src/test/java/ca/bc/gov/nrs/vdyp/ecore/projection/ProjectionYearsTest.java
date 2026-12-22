package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests {@link PolygonProjectionRunner#limitProjectionYears(int, int)}, the port of the calendar year limits in
 * VDYP7CORE_RunVDYPModel (vdyp7vdypmodel.for lines 227 - 233).
 */
class ProjectionYearsTest {

	@ParameterizedTest(name = "{0}")
	@CsvSource(
		{
				// case, requested start, requested end, expected start, expected end
				"range after 1500 is unchanged,          1950, 2050, 1950, 2050",
				"single year is unchanged,               2000, 2000, 2000, 2000",
				"start later than end is swapped,        2050, 1950, 1950, 2050",
				"start before 1500 is raised to 1500,    1400, 1850, 1500, 1850",
				"start of exactly 1500 is unchanged,     1500, 1850, 1500, 1850",
				"start of 1501 is unchanged,             1501, 1850, 1501, 1850",
				"both before 1500 are raised to 1500,    1300, 1450, 1500, 1500",
				"end before 1500 is raised then swapped, 1600, 1450, 1500, 1600" }
	)
	void testLimitProjectionYears(
			String description, int requestedStartYear, int requestedEndYear, int expectedStartYear, int expectedEndYear
	) {
		var years = PolygonProjectionRunner.limitProjectionYears(requestedStartYear, requestedEndYear);

		assertThat(years, is(new PolygonProjectionRunner.ProjectionYears(expectedStartYear, expectedEndYear)));
	}
}
