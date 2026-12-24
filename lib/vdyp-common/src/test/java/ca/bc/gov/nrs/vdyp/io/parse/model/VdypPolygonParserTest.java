package ca.bc.gov.nrs.vdyp.io.parse.model;

import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.isPolyId;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.NoSuchElementException;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.io.parse.common.ResourceParseException;
import ca.bc.gov.nrs.vdyp.test.LogCapture;
import ca.bc.gov.nrs.vdyp.test.MockFileResolver;
import ca.bc.gov.nrs.vdyp.test.TestUtils;

class VdypPolygonParserTest {

	@Test
	void testEmpty() throws IOException, ResourceParseException {
		var controlMap = TestUtils.loadControlMap();
		var resolver = new MockFileResolver("testResolver");

		try (var is = TestUtils.makeInputStream("")) {

			resolver.addStream("test.dat", is);

			var parser = new VdypPolygonParser().map("test.dat", resolver, controlMap);

			var stream = parser.get();

			assertTrue(!stream.hasNext(), "stream is not empty");

			assertThrows(NoSuchElementException.class, () -> stream.next());
		}
	}

	@Test
	void testOnePoly() throws IOException, ResourceParseException {
		var controlMap = TestUtils.loadControlMap();
		var resolver = new MockFileResolver("testResolver");

		try (var is = TestUtils.makeInputStream("01002 S000001 00     1970 CWH  A    99 37  1  1")) {

			resolver.addStream("test.dat", is);

			var parser = new VdypPolygonParser().map("test.dat", resolver, controlMap);

			var stream = parser.get();

			assertTrue(stream.hasNext(), "stream is empty");

			var result = stream.next();

			assertThat(
					result,
					allOf(
							hasProperty("polygonIdentifier", isPolyId("01002 S000001 00", 1970)),
							hasProperty("biogeoclimaticZone", hasProperty("alias", is("CWH")))
					)
			);

			assertTrue(!stream.hasNext(), "stream is not empty");

			assertThrows(NoSuchElementException.class, () -> stream.next());

		}
	}

	@Test
	void testMultiplePoly() throws IOException, ResourceParseException {
		var controlMap = TestUtils.loadControlMap();
		var resolver = new MockFileResolver("testResolver");

		try (
				var is = TestUtils.makeInputStream(
						"01002 S000001 00     1970 CWH  A    99 37  1  1",
						"01002 S000002 00     1970 CWH  A    98 15 75  1",
						"01002 S000003 00     1970 IDF  A    99 15 75  1"

				)
		) {

			resolver.addStream("test.dat", is);

			var parser = new VdypPolygonParser().map("test.dat", resolver, controlMap);

			var stream = parser.get();

			assertTrue(stream.hasNext(), "stream is empty");

			var result = stream.next();

			assertThat(
					result,
					allOf(
							hasProperty("polygonIdentifier", isPolyId("01002 S000001 00", 1970)),
							hasProperty("biogeoclimaticZone", hasProperty("alias", is("CWH")))
					)
			);

			assertTrue(stream.hasNext(), "stream is empty");

			result = stream.next();

			assertThat(
					result,
					allOf(
							hasProperty("polygonIdentifier", isPolyId("01002 S000002 00", 1970)),
							hasProperty("biogeoclimaticZone", hasProperty("alias", is("CWH")))
					)
			);

			assertTrue(stream.hasNext(), "stream is empty");

			result = stream.next();

			assertThat(
					result,
					allOf(
							hasProperty("polygonIdentifier", isPolyId("01002 S000003 00", 1970)),
							hasProperty("biogeoclimaticZone", hasProperty("alias", is("IDF")))
					)
			);

			assertTrue(!stream.hasNext(), "stream is not empty");

			assertThrows(NoSuchElementException.class, () -> stream.next());

		}
	}

	@Test
	void testNonPositiveForestedLandIsLogged() throws IOException, ResourceParseException {
		var controlMap = TestUtils.loadControlMap();
		var resolver = new MockFileResolver("testResolver");

		try (
				var log = new LogCapture(VdypPolygonParser.class);
				var is = TestUtils.makeInputStream("01002 S000001 00     1970 CWH  A     0 37  1  1")
		) {
			resolver.addStream("test.dat", is);

			var polygon = new VdypPolygonParser().map("test.dat", resolver, controlMap).get().next();

			assertThat(polygon.getPercentAvailable(), is(90f));
			assertThat(
					log.at(Level.WARNING),
					contains(
							hasProperty(
									"message",
									is(
											"Polygon 01002 S000001 00 percent-forested-land value 0.0 is <= 0.0; replacing with default 90.0"
									)
							)
					)
			);
		}
	}
}
