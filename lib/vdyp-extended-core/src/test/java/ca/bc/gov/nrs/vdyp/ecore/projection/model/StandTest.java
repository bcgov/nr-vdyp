package ca.bc.gov.nrs.vdyp.ecore.projection.model;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;

class StandTest {

	@Test
	void testDetermineSpeciesAgeAtYearReturnsCalculatedAgeFromMeasurementYear() {
		var stand = buildStand(2020, null, 10.6);

		assertEquals(16, stand.determineSpeciesAgeAtYear(2025));
	}

	@Test
	void testDetermineSpeciesAgeAtYearReturnsNullWhenSpeciesGroupAgeMissing() {
		var stand = buildStand(2020, null, null);

		assertNull(stand.determineSpeciesAgeAtYear(2025));
	}

	@Test
	void testDetermineSpeciesAgeAtYearReturnsNullWhenMeasurementYearNotPositive() {
		var stand = buildStand(null, null, 10.6);

		assertNull(stand.determineSpeciesAgeAtYear(2025));
	}

	@Test
	void testDetermineSpeciesAgeAtYearReturnsNullWhenRoundedSpeciesAgeNotPositive() {
		var stand = buildStand(2020, null, 0.4);

		assertNull(stand.determineSpeciesAgeAtYear(2025));
	}

	@Test
	void testDetermineSpeciesAgeAtYearUsesPolygonMeasurementYear() {
		var stand = buildStand(2020, 2023, 10.6);

		assertEquals(13, stand.determineSpeciesAgeAtYear(2025));
	}

	private Stand buildStand(Integer referenceYear, Integer yearOfDeath, Double totalAge) {
		var polygonBuilder = new Polygon.Builder();
		if (referenceYear != null) {
			polygonBuilder.referenceYear(referenceYear);
		}
		if (yearOfDeath != null) {
			polygonBuilder.yearOfDeath(yearOfDeath);
		}

		var polygon = polygonBuilder.build();
		var layer = new Layer.Builder().polygon(polygon).layerId("1").build();
		var stand = new Stand.Builder().layer(layer).sp0Code("P").build();

		var speciesGroupBuilder = new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(100.0);
		if (totalAge != null) {
			speciesGroupBuilder.totalAge(totalAge);
		}

		stand.addSpeciesGroup(speciesGroupBuilder.build(), 0);
		layer.addStand(stand);

		return stand;
	}

	/** VDYP-596: Stand.toDetailedString(), in the manner of VDYP7 V7Int_LogStandComponent. */
	@Nested
	class ToDetailedString {

		private static final String PL_DETAILS = "Age 80.0  , Ht 21.5 , SC 45 , SI 18.75, BHA 72.5  , YTBH 7.5 , "
				+ "Supplied Age 80.0, Ht 21.5, SI 18.75";
		private static final String NO_DETAILS = "Age N/A   , Ht N/A  , SC -4 , SI N/A, BHA N/A   , YTBH N/A , "
				+ "Supplied Age N/A, Ht N/A, SI N/A";

		Layer layer;

		@BeforeEach
		void setup() {
			var polygon = new Polygon.Builder().build();
			layer = new Layer.Builder().polygon(polygon).layerId("1").build();
		}

		Stand newStand(String sp0Code) {
			return new Stand.Builder().layer(layer).sp0Code(sp0Code).build();
		}

		Stand addStand(String sp0Code) {
			var stand = newStand(sp0Code);
			var speciesGroup = new Species.Builder().stand(stand).speciesCode(sp0Code).speciesPercent(0).build();
			stand.addSpeciesGroup(speciesGroup, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);
			return stand;
		}

		void addPl(Stand stand, double percent) {
			stand.addSp64(
					new Species.Builder().stand(stand).speciesCode("PL").speciesPercent(percent).totalAge(80.0)
							.dominantHeight(21.5).siteCurve(SiteIndexEquation.SI_PLI_THROWER).siteIndex(18.75)
							.ageAtBreastHeight(72.5).yearsToBreastHeight(7.5).build()
			);
		}

		void addPli(Stand stand, double percent) {
			stand.addSp64(new Species.Builder().stand(stand).speciesCode("PLI").speciesPercent(percent).build());
		}

		@Test
		void testListsSpeciesGroupThenSp64Composition() {
			var stand = addStand("PL");
			addPl(stand, 60.0);
			addPli(stand, 40.0);

			assertThat(
					stand.toDetailedString(), is(
							"PL 100.0%, " + PL_DETAILS + " --> SP64 Composition:  " //
									+ "PL  60.0%, " + PL_DETAILS + "    " //
									+ "PLI 40.0%, " + NO_DETAILS
					)
			);
		}

		@Test
		void testOrdersSp64sByDecreasingPercent() {
			var stand = addStand("PL");
			addPli(stand, 30.0);
			addPl(stand, 70.0);

			var description = stand.toDetailedString();

			assertThat(description, containsString(" --> SP64 Composition:  PL  70.0%, "));
			assertThat(description, endsWith("    PLI 30.0%, " + NO_DETAILS));
		}

		@Test
		void testWithoutSpeciesGroupReportsNotPartOfStand() {
			var stand = newStand("PL");

			assertThat(stand.toDetailedString(), is("PL  Not a part of the stand."));
		}
	}
}
