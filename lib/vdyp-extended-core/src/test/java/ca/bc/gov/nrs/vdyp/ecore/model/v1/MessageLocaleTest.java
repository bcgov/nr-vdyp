package ca.bc.gov.nrs.vdyp.ecore.model.v1;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Message text must not depend on the locale of the machine. French uses a comma as the decimal separator.
 */
class MessageLocaleTest {

	private Locale originalLocale;

	@BeforeEach
	void useFrenchLocale() {
		originalLocale = Locale.getDefault();
		Locale.setDefault(Locale.CANADA_FRENCH);
	}

	@AfterEach
	void restoreLocale() {
		Locale.setDefault(originalLocale);
	}

	@Test
	void testPolygonMessage() {
		assertThat(
				PolygonMessageKind.LOW_SITE_INDEX_WARNING_2.format(1.2345),
				is("very low site index 1.23. Site index not calculated")
		);
	}

	@Test
	void testValidationMessage() {
		assertThat(
				new ValidationMessage(ValidationMessageKind.PERCENTAGES_INCREASING, 13919428L, "1", 60.5, 2)
						.getMessage(),
				is("Polygon 13919428 Layer 1: percent 60.5 at index 2 is larger than a preceding percentage")
		);
	}
}
