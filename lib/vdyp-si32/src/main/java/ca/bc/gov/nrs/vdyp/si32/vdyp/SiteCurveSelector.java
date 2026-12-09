package ca.bc.gov.nrs.vdyp.si32.vdyp;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import ca.bc.gov.nrs.vdyp.si32.enumerations.SpeciesRegion;
import ca.bc.gov.nrs.vdyp.sindex.Sindxdll;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexSpecies;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.CommonCalculatorException;

/**
 * Selects the Site Index curve to use for a species in a region.
 * <p>
 * This replaces the curve state that VDYP_GetCurrentSICurve kept in the species table. The shared instance,
 * {@link #getInstance()}, always applies the VDYP7 site curve remapping ({@link #VDYP7_SITE_CURVE_REMAP}), so every
 * caller gets the same curves that VDYP7 uses, whether or not it went through the backend or batch service.
 * <p>
 * The remapping is applied as a filter each time a curve is looked up. The SINDEX default curves are cached, but the
 * cache only ever holds the unmodified SINDEX value, so the result does not depend on the order of lookups.
 * <p>
 * Instances are read only: the curves cannot be changed after construction, so one projection can never change the
 * curves that another projection in the same JVM uses. VDYP7's VDYP_SetCurrentSICurve (SiteTool_SetSICurve) is
 * deliberately not ported. If a projection ever needs different curves, give it its own instance constructed with the
 * remapping it needs, rather than changing the shared one.
 * <p>
 * Instances are thread safe.
 */
public final class SiteCurveSelector {

	/**
	 * The site curve remapping that VDYP7 applies to every species and region at start up (vdyp7interface.c,
	 * V7Ext_InitializeExtended, 2004/10/01): the Spruce curves 85 (SI_SW_GOUDNIGH, plantation) and 112
	 * (SI_SW_GOUDIE_PLAAC, plantation with age correction) are replaced by curve 106 (SI_SW_GOUDIE_NATAC, natural with
	 * age correction).
	 */
	public static final Map<SiteIndexEquation, SiteIndexEquation> VDYP7_SITE_CURVE_REMAP;

	static {
		var remap = new EnumMap<SiteIndexEquation, SiteIndexEquation>(SiteIndexEquation.class);
		remap.put(SiteIndexEquation.SI_SW_GOUDNIGH, SiteIndexEquation.SI_SW_GOUDIE_NATAC);
		remap.put(SiteIndexEquation.SI_SW_GOUDIE_PLAAC, SiteIndexEquation.SI_SW_GOUDIE_NATAC);
		VDYP7_SITE_CURVE_REMAP = Collections.unmodifiableMap(remap);
	}

	private static final SiteCurveSelector INSTANCE = new SiteCurveSelector(VDYP7_SITE_CURVE_REMAP);

	/**
	 * @return the shared selector, which always applies {@link #VDYP7_SITE_CURVE_REMAP}.
	 */
	public static SiteCurveSelector getInstance() {
		return INSTANCE;
	}

	private final Map<SiteIndexEquation, SiteIndexEquation> remap;

	/** SINDEX default curves, per region and species code. Values are computed once and never modified. */
	private final Map<SpeciesRegion, ConcurrentMap<String, SiteIndexEquation>> sindexDefaults = new EnumMap<>(
			SpeciesRegion.class
	);

	/**
	 * Create a selector that applies the given remapping to the SINDEX default curves. Production code uses
	 * {@link #getInstance()}; this constructor exists so that a caller (for example a test) can use a different, but
	 * equally fixed, set of curves.
	 *
	 * @param remap the remapping to apply; an empty map leaves the SINDEX defaults unchanged.
	 */
	public SiteCurveSelector(Map<SiteIndexEquation, SiteIndexEquation> remap) {
		var copy = new EnumMap<SiteIndexEquation, SiteIndexEquation>(SiteIndexEquation.class);
		copy.putAll(remap);
		this.remap = Collections.unmodifiableMap(copy);

		for (var region : SpeciesRegion.values()) {
			sindexDefaults.put(region, new ConcurrentHashMap<>());
		}
	}

	/**
	 * @return the remapping this selector applies to the SINDEX default curves.
	 */
	public Map<SiteIndexEquation, SiteIndexEquation> getRemap() {
		return remap;
	}

	/**
	 * VDYP_GetCurrentSICurve
	 * <p>
	 * Determines the Site Index curve to use for the species in the region: the SINDEX default curve after remapping.
	 *
	 * @param sp64Name the species short ("code") name such as "ABAL"
	 * @param region   the region under consideration
	 * @return the curve to use. SI_NO_EQUATION is returned if the species or region was not recognized.
	 */
	public SiteIndexEquation getCurrentCurve(String sp64Name, SpeciesRegion region) {

		if (sp64Name == null || region == null) {
			return SiteIndexEquation.SI_NO_EQUATION;
		}

		var sindexDefault = sindexDefaults.get(region)
				.computeIfAbsent(sp64Name, name -> lookUpSindexDefaultCurve(name, region));
		return remap.getOrDefault(sindexDefault, sindexDefault);
	}

	private static SiteIndexEquation lookUpSindexDefaultCurve(String sp64Name, SpeciesRegion region) {
		try {
			SiteIndexSpecies sindexSpecies = Sindxdll.SpecRemap(sp64Name, region == SpeciesRegion.COAST ? 'A' : 'D');
			return Sindxdll.DefCurve(sindexSpecies);
		} catch (CommonCalculatorException e) {
			return SiteIndexEquation.SI_NO_EQUATION;
		}
	}
}
