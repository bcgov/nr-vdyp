package ca.bc.gov.nrs.vdyp.si32;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.si32.enumerations.SpeciesRegion;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SiteCurveSelector;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;

class SiteCurveSelectorTest {

	@Test
	void testRemapMatchesVdyp7() {
		// vdyp7interface.c V7Ext_InitializeExtended: curves 85 and 112 are mapped to 106
		var remap = SiteCurveSelector.VDYP7_SITE_CURVE_REMAP;
		assertThat(remap, aMapWithSize(2));
		assertThat(remap, hasEntry(SiteIndexEquation.SI_SW_GOUDNIGH, SiteIndexEquation.SI_SW_GOUDIE_NATAC));
		assertThat(remap, hasEntry(SiteIndexEquation.SI_SW_GOUDIE_PLAAC, SiteIndexEquation.SI_SW_GOUDIE_NATAC));
		assertThrows(
				UnsupportedOperationException.class,
				() -> remap.put(SiteIndexEquation.SI_ACB_HUANG, SiteIndexEquation.SI_SW_GOUDIE_NATAC)
		);
	}

	@Test
	void testSharedInstanceAlwaysRemaps() {
		var instance = SiteCurveSelector.getInstance();
		assertThat(SiteCurveSelector.getInstance(), sameInstance(instance));
		assertThat(instance.getRemap(), is(SiteCurveSelector.VDYP7_SITE_CURVE_REMAP));

		for (var region : SpeciesRegion.values()) {
			assertThat(instance.getCurrentCurve("SW", region), is(SiteIndexEquation.SI_SW_GOUDIE_NATAC));
		}
	}

	@Test
	void testWithoutRemapReturnsSindexDefault() {
		var unit = new SiteCurveSelector(Map.of());
		assertThat(unit.getCurrentCurve("SW", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_SW_GOUDIE_PLAAC));
		assertThat(unit.getCurrentCurve("AC", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_ACB_HUANGAC));
	}

	@Test
	void testRemapDoesNotAffectOtherCurves() {
		var unit = new SiteCurveSelector(SiteCurveSelector.VDYP7_SITE_CURVE_REMAP);
		assertThat(unit.getCurrentCurve("AC", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_ACB_HUANGAC));
		assertThat(unit.getCurrentCurve("PLI", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_PLI_THROWER));
	}

	@Test
	void testNullOrUnknownInputs() {
		var unit = new SiteCurveSelector(SiteCurveSelector.VDYP7_SITE_CURVE_REMAP);
		assertThat(unit.getCurrentCurve(null, SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_NO_EQUATION));
		assertThat(unit.getCurrentCurve("SW", null), is(SiteIndexEquation.SI_NO_EQUATION));
		assertThat(unit.getCurrentCurve("ZZZ", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_NO_EQUATION));
	}

	@Test
	void testReadOnly() {
		// Only lookups are public: there is no way to change the curves of an instance, so one projection cannot change
		// the curves another projection in the same JVM uses.
		var publicMethods = Arrays.stream(SiteCurveSelector.class.getDeclaredMethods())
				.filter(m -> Modifier.isPublic(m.getModifiers())).map(Method::getName).collect(Collectors.toSet());
		assertThat(publicMethods, containsInAnyOrder("getInstance", "getRemap", "getCurrentCurve"));

		assertThrows(
				UnsupportedOperationException.class,
				() -> SiteCurveSelector.getInstance().getRemap()
						.put(SiteIndexEquation.SI_SW_GOUDIE_PLAAC, SiteIndexEquation.SI_SW_GOUDIE_PLAAC)
		);
	}

	@Test
	void testConstructorCopiesRemap() {
		var remap = new EnumMap<SiteIndexEquation, SiteIndexEquation>(SiteIndexEquation.class);
		var unit = new SiteCurveSelector(remap);
		remap.put(SiteIndexEquation.SI_SW_GOUDIE_PLAAC, SiteIndexEquation.SI_SW_GOUDIE_NATAC);
		assertThat(unit.getCurrentCurve("SW", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_SW_GOUDIE_PLAAC));
	}

	@Test
	void testInstancesAreIndependent() {
		var unmapped = new SiteCurveSelector(Map.of());
		assertThat(unmapped.getCurrentCurve("SW", SpeciesRegion.INTERIOR), is(SiteIndexEquation.SI_SW_GOUDIE_PLAAC));
		assertThat(
				SiteCurveSelector.getInstance().getCurrentCurve("SW", SpeciesRegion.INTERIOR),
				is(SiteIndexEquation.SI_SW_GOUDIE_NATAC)
		);
	}
}
