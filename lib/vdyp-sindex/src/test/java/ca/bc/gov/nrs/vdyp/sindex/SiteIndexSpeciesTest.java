package ca.bc.gov.nrs.vdyp.sindex;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexSpecies;

class SiteIndexSpeciesTest {

	@Test
	void testUnknownIndexMessage() {
		var ex = assertThrows(IllegalArgumentException.class, () -> SiteIndexSpecies.getByIndex(9999));

		assertThat(ex.getMessage(), is("Index 9999 doesn't exist in SiteIndexSpecies"));
	}
}
