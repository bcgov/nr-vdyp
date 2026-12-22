package ca.bc.gov.nrs.vdyp.si32;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import ca.bc.gov.nrs.vdyp.si32.bec.BecZone;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsBiomassConversionSupportedEcoZone;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsBiomassConversionSupportedGenera;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsBiomassConversionSupportedSpecies;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsDeadConversionParams;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsLiveConversionParams;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsTreeClass;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsTreeGenus;
import ca.bc.gov.nrs.vdyp.si32.cfs.CfsTreeSpecies;
import ca.bc.gov.nrs.vdyp.si32.enumerations.SI32Enum;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SP0Name;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SP64Name;

class NonStandardEnumMemberTest {

	static Stream<SI32Enum<?>> nonStandardMembers() {
		return Stream.of(
				BecZone.UNKNOWN, CfsBiomassConversionSupportedEcoZone.UNKNOWN,
				CfsBiomassConversionSupportedGenera.INVALID, CfsBiomassConversionSupportedSpecies.UNKNOWN,
				CfsDeadConversionParams.UNKNOWN, CfsLiveConversionParams.UNKNOWN, CfsTreeClass.UNKNOWN,
				CfsTreeGenus.UNKNOWN, CfsTreeSpecies.UNKNOWN, SP0Name.UNKNOWN, SP64Name.UNKNOWN
		);
	}

	@ParameterizedTest
	@MethodSource("nonStandardMembers")
	void testOffsetMessage(SI32Enum<?> member) {
		var ex = assertThrows(UnsupportedOperationException.class, member::getOffset);

		assertThat(ex.getMessage(), endsWith(" on " + member + " as it's not a standard member of the enumeration"));
	}

	@Test
	void testTextMessage() {
		var member = CfsBiomassConversionSupportedSpecies.UNKNOWN;

		var ex = assertThrows(UnsupportedOperationException.class, member::getText);

		assertThat(
				ex.getMessage(), endsWith("getText on " + member + " as it's not a standard member of the enumeration")
		);
	}
}
