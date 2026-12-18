package ca.bc.gov.nrs.vdyp.ecore.projection.model;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvLayerRecordBean.SpeciesDetails;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.InventoryStandard;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;
import ca.bc.gov.nrs.vdyp.sindex.Reference;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexAgeType;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEstimationType;
import ca.bc.gov.nrs.vdyp.sindex.exceptions.CommonCalculatorException;

/**
 * Holds all the information surrounding a single species component.
 */
public class Species implements Comparable<Species> {

	private static final Logger logger = LoggerFactory.getLogger(Species.class);

	// BUSINESS KEY - all fields not nullable

	/** The Stand containing the Species. */
	private Stand stand;

	/**
	 * If this represents an Sp0 (a Species Group), this field stores its Sp0 code. If this represents an Sp64, this
	 * field stores its Sp64 code.
	 */
	private String speciesCode;

	// Required Members

	private double speciesPercent = 0.0;

	// Optional Members - never set these directly; always call the setter.

	private Double totalAge;
	private Double ageAtBreastHeight;
	private Double dominantHeight;
	private Double siteIndex;
	private Double yearsToBreastHeight;
	private SiteIndexEquation siteCurve;
	private boolean haveComputedSiteIndex;

	private Double suppliedTotalAge;
	private Double suppliedDominantHeight;
	private Double suppliedSiteIndex;

	private int standSuppliedOrderIndex;
	// The number of duplicates of this species.

	private Integer nDuplicates = 0;

	/**
	 * For each of the times this species was supplied, this array holds the individual species percents that were
	 * supplied. This is necessary because when projected results are requested, those results will have to be prorated
	 * by the input percent.
	 */
	private Map<Integer /* duplicate number */, Double> percentsPerDuplicate = new HashMap<>();

	private Species() {
	}

	public Stand getStand() {
		return stand;
	}

	public String getSpeciesCode() {
		return speciesCode;
	}

	public double getSpeciesPercent() {
		return speciesPercent;
	}

	public Double getTotalAge() {
		return totalAge;
	}

	public Double getAgeAtBreastHeight() {
		return ageAtBreastHeight;
	}

	public Double getDominantHeight() {
		return dominantHeight;
	}

	public Double getSiteIndex() {
		return siteIndex;
	}

	public boolean getHaveComputedSiteIndex() {
		return haveComputedSiteIndex;
	}

	public Double getYearsToBreastHeight() {
		return yearsToBreastHeight;
	}

	public SiteIndexEquation getSiteCurve() {
		return siteCurve;
	}

	public Double getSuppliedTotalAge() {
		return suppliedTotalAge;
	}

	public Double getSuppliedDominantHeight() {
		return suppliedDominantHeight;
	}

	public Double getSuppliedSiteIndex() {
		return suppliedSiteIndex;
	}

	public Integer getNDuplicates() {
		return nDuplicates;
	}

	public int getStandSuppliedOrderIndex() {
		return standSuppliedOrderIndex;
	}

	public Map<Integer, Double> getPercentsPerDuplicate() {
		return percentsPerDuplicate;
	}

	// MUTABLE field setters

	public void setTotalAge(Double totalAge) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.totalAge = totalAge;
		if (this.suppliedTotalAge == null) {
			this.suppliedTotalAge = this.totalAge;
		}
	}

	public void setSiteIndex(Double siteIndex) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.siteIndex = siteIndex;
		if (this.suppliedSiteIndex == null) {
			this.suppliedSiteIndex = this.siteIndex;
		}
	}

	public void setDominantHeight(Double dominantHeight) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.dominantHeight = dominantHeight;
		if (this.suppliedDominantHeight == null) {
			this.suppliedDominantHeight = this.dominantHeight;
		}
	}

	public void setYearsToBreastHeight(Double yearsToBreastHeight) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.yearsToBreastHeight = yearsToBreastHeight;
	}

	public void setAgeAtBreastHeight(Double ageAtBreastHeight) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.ageAtBreastHeight = ageAtBreastHeight;
	}

	void resetDominantHeight() {
		stand.getLayer().getPolygon().ensureUnlocked();

		setDominantHeight(null);
	}

	void setSiteCurve(SiteIndexEquation siteCurve) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.siteCurve = siteCurve;
	}

	void setStandSuppliedOrderIndex(int standSuppliedOrderIndex) {
		this.standSuppliedOrderIndex = standSuppliedOrderIndex;
	}

	/**
	 * Adjust the percentage of the species (and the duplicate within the species) by the given amount.
	 *
	 * @param adjustment       the adjustment amount, possibly negative.
	 * @param duplicationIndex the duplication index to adjust. If the species has no duplicates, supply 0.
	 */
	public void adjustSpeciesPercent(double adjustment, int duplicationIndex) {
		stand.getLayer().getPolygon().ensureUnlocked();

		this.speciesPercent += adjustment;
		this.percentsPerDuplicate.put(duplicationIndex, this.percentsPerDuplicate.get(duplicationIndex) + adjustment);
	}

	public static class Builder {
		private Species species = new Species();
		private boolean speciesPercentHasBeenSet = false;

		public Builder stand(Stand stand) {
			species.stand = stand;
			return this;
		}

		public Builder speciesCode(String speciesCode) {
			species.speciesCode = speciesCode;
			return this;
		}

		public Builder speciesPercent(double speciesPercent) {
			species.speciesPercent = speciesPercent;
			speciesPercentHasBeenSet = true;
			return this;
		}

		public Builder ageAtBreastHeight(Double ageAtBreastHeight) {
			species.setAgeAtBreastHeight(ageAtBreastHeight);
			return this;
		}

		public Builder totalAge(Double totalAge) {
			species.setTotalAge(totalAge);
			return this;
		}

		public Builder dominantHeight(Double dominantHeight) {
			species.setDominantHeight(dominantHeight);
			return this;
		}

		public Builder siteIndex(Double siteIndex) {
			species.setSiteIndex(siteIndex);
			return this;
		}

		public Builder yearsToBreastHeight(Double yearsToBreastHeight) {
			species.setYearsToBreastHeight(yearsToBreastHeight);
			return this;
		}

		public Builder siteCurve(SiteIndexEquation siteCurve) {
			species.setSiteCurve(siteCurve);
			return this;
		}

		public Builder standSuppliedOrderIndex(int index) {
			species.setStandSuppliedOrderIndex(index);
			return this;
		}

		public Species build() {
			if (species.speciesCode == null) {
				throw new IllegalStateException("Attempt to create a Species with no species code");
			}

			if (species.stand == null) {
				throw new IllegalStateException("Attempt to create a Species with no parent (Stand) component given");
			}

			if (!speciesPercentHasBeenSet) {
				throw new IllegalStateException("Attempt to create a Species with no species percentage given");
			}

			species.percentsPerDuplicate.put(0, species.speciesPercent);

			return species;
		}
	}

	/**
	 * Determine if the Site information for this species is equivalent to that of <code>other</code>, a
	 * <code>SpeciesDetails</code> instance. Note that SpeciesDetail does not contain a full set of Site information -
	 * only age and dominant height, and then only for certain species of a layer. Fields that are <code>other</code> in
	 * either are considered equivalent.
	 *
	 * @param other the SpeciesDetails object to compare against
	 * @return as described
	 * @see SpeciesDetails
	 */
	public boolean equivalentSiteInfo(SpeciesDetails other) {

		return equivalentSiteInfoValue(this.totalAge, other.estimatedAge())
				&& equivalentSiteInfoValue(this.dominantHeight, other.estimatedHeight());
	}

	/**
	 * Determine if the Site information for this species is equivalent to that of <code>other</code>. Fields that are
	 * <code>other</code> in either are considered equivalent.
	 *
	 * @param other the Species object to compare against
	 * @return as described
	 */
	public boolean equivalentSiteInfo(Species other) {

		return equivalentSiteInfoValue(this.totalAge, other.totalAge)
				&& equivalentSiteInfoValue(this.dominantHeight, other.dominantHeight)
				&& equivalentSiteInfoValue(this.siteIndex, other.siteIndex)
				&& equivalentSiteInfoValue(this.yearsToBreastHeight, other.yearsToBreastHeight)
				&& equivalentSiteInfoValue(this.ageAtBreastHeight, other.ageAtBreastHeight)
				&& equivalentSiteInfoValue(this.siteCurve, other.siteCurve);
	}

	private <T> boolean equivalentSiteInfoValue(T d1, T d2) {
		return d1 == null || d2 == null || d1.equals(d2);
	}

	/**
	 * A duplicate of an existing species (sp64) has been supplied for a stand. Merge the duplicate into this species.
	 *
	 * @param duplicate
	 */
	public void addDuplicate(Species duplicate) {

		speciesPercent += duplicate.getSpeciesPercent();
		percentsPerDuplicate.put(nDuplicates++, duplicate.getSpeciesPercent());

		if (getTotalAge() == null) {
			setTotalAge(duplicate.getTotalAge());
		}

		if (getDominantHeight() == null) {
			setDominantHeight(duplicate.getDominantHeight());
		}

		if (getSiteIndex() == null) {
			setSiteIndex(duplicate.getSiteIndex());
		}

		if (getYearsToBreastHeight() == null) {
			setYearsToBreastHeight(duplicate.getYearsToBreastHeight());
		}

		if (getAgeAtBreastHeight() == null) {
			setAgeAtBreastHeight(duplicate.getAgeAtBreastHeight());
		}

		if (getSiteCurve() == null) {
			setSiteCurve(duplicate.getSiteCurve());
		}
	}

	/**
	 * A new species has been added to the Stand of which this Species is the Species Group. Update this Species (Group)
	 * to reflect this.
	 *
	 * @param sp64 the sp64 added.
	 */
	public void updateAfterSp64Added(Species sp64) {

		speciesPercent += sp64.speciesPercent;

		Validate.isTrue(nDuplicates == 0, "Species.updateAfterSp64Added: nDuplicates must be zero");
		this.percentsPerDuplicate.put(0, speciesPercent);

		if (totalAge == null && sp64.getTotalAge() != null) {
			suppliedDominantHeight = sp64.getSuppliedDominantHeight();
			suppliedSiteIndex = sp64.getSiteIndex();
			suppliedTotalAge = sp64.getSuppliedTotalAge();

			updateSiteInfo(sp64);
		}
	}

	/**
	 * Update the site information of this sp0 from that of the given sp64.
	 *
	 * @param sp64 the sp64 in question.
	 */
	public void updateSiteInfo(Species sp64) {

		ageAtBreastHeight = sp64.getAgeAtBreastHeight();
		siteCurve = sp64.getSiteCurve();
		totalAge = sp64.getTotalAge();
		dominantHeight = sp64.getDominantHeight();
		siteIndex = sp64.getSiteIndex();
		yearsToBreastHeight = sp64.getYearsToBreastHeight();
	}

	/**
	 * V7Int_FillInSpeciesComponent
	 *
	 * This species has been added to a layer (and polygon.) Infer the values of undefined fields from the context,
	 * where possible.
	 */
	public void calculateUndefinedFieldValues(ProjectionContext context) {

		Layer layer = this.stand.getLayer();
		Polygon polygon = layer.getPolygon();

		boolean isCoastal = polygon.getIsCoastal();

		boolean haveComputedSiteIndexCurve = false;
		boolean haveComputedTotalAge = false;
		boolean haveComputedAgeAtBreastHeight = false;
		boolean haveComputedYearsToBreastHeight = false;
		boolean haveComputedDominantHeight = false;
		haveComputedSiteIndex = false;

		boolean keepTrying = true;
		while (keepTrying) {

			keepTrying = false;

			if (siteCurve != null) {

				if (!haveComputedSiteIndex && siteIndex == null && eval(totalAge) >= 30.0 && eval(dominantHeight) > 0) {

					this.setSiteIndex(determineSiteIndexFromDominantHeightAndAge());

					keepTrying = true;
					haveComputedSiteIndex = true;

					logger.debug(
							"{}: calculated Site Index using dominantHeightAndAgeToSiteIndex with parameters:", this
					);
					logger.debug(
							"   {}: {} ('{}')", "Site Curve Number", siteCurve, SiteTool.getSICurveName(siteCurve)
					);
					logger.debug("   {}: {}", "Total Age", totalAge);
					logger.debug("   {}: {}", "Dominant Height", dominantHeight);
					logger.debug("   {}: {}", "Resulting Site Index", siteIndex);
				}

				if (!haveComputedYearsToBreastHeight && yearsToBreastHeight == null && siteIndex != null) {

					try {
						this.setYearsToBreastHeight(SiteTool.yearsToBreastHeight(siteCurve, siteIndex));

						keepTrying = true;
						haveComputedYearsToBreastHeight = true;

						logger.debug(
								"{}: calculated Years to Breast Height using {} with parameters:",
								"SiteTool_YearsToBreastHeight", this
						);
						logger.debug(
								"   {}: {} ('{}')", "Site Curve Number", siteCurve, SiteTool.getSICurveName(siteCurve)
						);
						logger.debug("   {}: {}", "Site Index", siteIndex);
						logger.debug("   {}: {}", "Result", yearsToBreastHeight);

					} catch (CommonCalculatorException e) {
						logger.error(
								"CommonCalculatorException encountered in call SiteTool.yearsToBreastHeight({}, {}){}; not computing Years to Breast Height",
								siteCurve, siteIndex, e.getMessage() != null ? ": reason " + e.getMessage() : ""
						);
					}
				}

				// When we encounter FIPSTART Non-Productive polygons, apply the following condition:
				//
				// If Total_Age - YTBH <= 0.5 then
				// YTBH = MAX (0.1 , TotalAge - 0.6)
				if (polygon.getInventoryStandard() == InventoryStandard.FIP && eval(totalAge) >= 0.0
						&& eval(totalAge) - eval(yearsToBreastHeight) <= 0.5
						&& ("NP".equals(polygon.getNonProductiveDescriptor())
								|| "AF".equals(polygon.getNonProductiveDescriptor()))) {

					logger.debug(
							"{}: applying Special Case YTBH Calculation where species has the following attributes:",
							this
					);
					logger.debug("   FIP Inventory Standard");
					logger.debug("   Non-Productive Polygon ({})", polygon.getInventoryStandard());
					logger.debug("   Total Age ({}) - Computed YTBH ({}) is <= 0.5", totalAge, yearsToBreastHeight);
					logger.debug("   Applying Special Case YTBH Calculation of: YTBH = MAX( 0.1, TotalAge - 0.6 )");

					double newYearsToBreastHeight = totalAge - 0.6;
					if (newYearsToBreastHeight < 0.1) {
						newYearsToBreastHeight = 0.1;
					}

					setYearsToBreastHeight(newYearsToBreastHeight);

					logger.debug("   (Re)calculated Years to Breast Height to be {}", newYearsToBreastHeight);
				}

				if (!haveComputedTotalAge && totalAge == null && eval(dominantHeight) > 0.0 && eval(siteIndex) > 0.0) {

					this.setTotalAge(determineAgeFromDominantHeightAndSiteIndex());

					keepTrying = true;
					haveComputedTotalAge = true;

					logger.debug(
							"{}: calculated Total Age using dominantHeightAndSiteIndexToAge with parameters:", this
					);
					logger.debug(
							"   {}: {} ('{}')", "Site Curve Number", siteCurve, SiteTool.getSICurveName(siteCurve)
					);
					logger.debug("   {}: {}", "Dominant Height", dominantHeight);
					logger.debug("   {}: {}", "Site Index", siteIndex);
					logger.debug("   {}: {}", "Years to Breast Height", yearsToBreastHeight);
					logger.debug("   {}: {}", "Result", totalAge);
				}

				if (!haveComputedDominantHeight && dominantHeight == null && eval(totalAge) > 0.0
						&& eval(siteIndex) > 0.0) {

					setDominantHeight(determineDominantHeightFromAgeAndSiteIndex());

					keepTrying = true;
					haveComputedDominantHeight = true;

					logger.debug(
							"{}: calculated Dominant Height using totalAgeAndSiteIndexToDominantHeight with parameters:",
							this
					);
					logger.debug(
							"   {}: {} ('{}')", "Site Curve Number", siteCurve, SiteTool.getSICurveName(siteCurve)
					);
					logger.debug("   {}: {}", "Total Age", totalAge);
					logger.debug("   {}: {}", "Site Index", siteIndex);
					logger.debug("   {}: {}", "Years to Breast Height", yearsToBreastHeight);
					logger.debug("   {}: {}", "Result", dominantHeight);

					// If the height could not be calculated, or is <= 0, substitute a nominal height
					if (dominantHeight == null || dominantHeight <= 0) {
						dominantHeight = 0.01;
						logger.debug("   clamped computed Dominant Height to {}", dominantHeight);
					}
				}
			} else if (!haveComputedSiteIndexCurve) {

				var shortName = SiteTool.getSpeciesShortName(SiteTool.getSpeciesIndex(speciesCode));
				setSiteCurve(SiteTool.getSICurve(shortName, isCoastal));

				keepTrying = true;
				haveComputedSiteIndexCurve = true;

				logger.debug(
						"{}: determined Site Curve to be: {} {}", this, SiteTool.getSICurveName(siteCurve), siteCurve
				);
			}

			if (!haveComputedTotalAge && totalAge == null && eval(ageAtBreastHeight) > 0.0
					&& eval(yearsToBreastHeight) >= 0.0) {

				setTotalAge(SiteTool.breastHeightAgeToTotalAge(ageAtBreastHeight, yearsToBreastHeight));

				keepTrying = true;
				haveComputedTotalAge = true;

				logger.debug("{}: calculated Total Age to be {}", this, totalAge);
			}

			if (!haveComputedAgeAtBreastHeight && ageAtBreastHeight == null && eval(totalAge) > 0.0
					&& eval(yearsToBreastHeight) >= 0.0) {

				var ageAtBreastHeightRef = new Reference<Double>(Vdyp7Constants.EMPTY_DECIMAL);
				var yearsToBreastHeightRef = new Reference<Double>(yearsToBreastHeight);
				var computedTotalAgeRef = new Reference<Double>(totalAge);

				SiteTool.fillInAgeTriplet(computedTotalAgeRef, ageAtBreastHeightRef, yearsToBreastHeightRef);
				/**
				 * 2003/12/02 According to Cam's Dec. 2, 2003 e-mail, if the computed BHAge works out to exactly -9.0,
				 * we will add 0.2 to avoid the special flag of -9.0
				 */
				if (ageAtBreastHeightRef.get() == Vdyp7Constants.EMPTY_DECIMAL) {
					ageAtBreastHeightRef.set(ageAtBreastHeightRef.get() + 0.2f);
					yearsToBreastHeight -= 0.2f;
				}
				setAgeAtBreastHeight(ageAtBreastHeightRef.get());

				keepTrying = true;
				haveComputedAgeAtBreastHeight = true;

				logger.debug("{}: calculated Years to Breast Height to be: {}", this, yearsToBreastHeightRef.get());
			}

			if (context != null
					&& context.getParams().containsOption(Parameters.ExecutionOption.ALLOW_AGGRESSIVE_VALUE_ESTIMATION)
					&& ageAtBreastHeight == null && totalAge == null && dominantHeight == null && siteIndex != null
					&& yearsToBreastHeight != null) {
				/*
				 * Mimic WinVDYP value estimation for Model Parameters 2004/03/17 In this case we have a species with an
				 * associated site index value but no age/height pair. Based on e-mails and conversations with Cam
				 * today, we need to consider and perform the following: - The underlying models require an age (but not
				 * height) - The BHAge will be assumed to be 1.0 - Total Age will be determined from this.
				 *
				 * Note for VDYP8 like for like. While that age is calculated and passed in as the age to use it is
				 * truncated to the closest short because that is how the engine treats estimated age, do not actually
				 * SET ageAtBreastHeight to 1. use that value to calculate an age and then use that age as though it
				 * were passed in
				 *
				 */
				keepTrying = true;
				var ageAtBreastHeightRef = new Reference<Double>(1.0);
				var yearsToBreastHeightRef = new Reference<Double>(yearsToBreastHeight);
				var computedTotalAgeRef = new Reference<Double>(Vdyp7Constants.EMPTY_DECIMAL);

				SiteTool.fillInAgeTriplet(computedTotalAgeRef, ageAtBreastHeightRef, yearsToBreastHeightRef);

				haveComputedTotalAge = true;
				totalAge = Math.floor(computedTotalAgeRef.get());
				logger.debug(
						"{}: using WinVDYP estimation technique assuming age at Breast Height 1.0 to calculate a total age of {}",
						this, totalAge
				);
			}
		}

		// If any computations result in values less than zero, reset those to null (i.e., not computed.)

		if (dominantHeight != null && dominantHeight < 0.0) {
			setDominantHeight(null);
		}

		if (siteIndex != null && siteIndex < 0.0) {
			setSiteIndex(null);
		}

		if (totalAge != null && totalAge < 0.0) {
			setTotalAge(null);
		}

		if (yearsToBreastHeight != null && yearsToBreastHeight < 0.0) {
			setYearsToBreastHeight(null);
		}
	}

	private double eval(Double d) {
		return d == null ? Vdyp7Constants.EMPTY_DECIMAL : d;
	}

	public Double determineDominantHeightFromAgeAndSiteIndex() {
		return determineDominantHeightFromAgeAndSiteIndex(totalAge, siteIndex, yearsToBreastHeight, siteCurve);
	}

	/**
	 * <b>V7Int_AgeSIToHt</b>
	 * <p>
	 * Computes dominant height given an Age and Site Index
	 * <p>
	 * <b>Remarks</b>
	 * <p>
	 * This routine is a wrapper to the SiteTool library that adds some additional business logic around computing
	 * height taking advantage of some information available to it that is not available in the SiteTool library.
	 * <p>
	 * These business rules are as follows (see IPSCB220.doc and refer to the section pertaining to polygon
	 * DCK/092G046/0247):
	 * <p>
	 * When Site Index returned by SINDEX is < 2.0m, then
	 * <ul>
	 * <li>set Site Index to NULL
	 * <li>return projected age as usual
	 * <li>return projected height as equal to input height
	 * <li>do not submit polygon to VRISTART or FIPSTART
	 * <li>set per Hectare yields to null
	 * <li>issue an appropriate warning message
	 * </ul>
	 *
	 * @return as described, and <code>null</code> if the dominant height could not be computed.
	 */
	public Double determineDominantHeightFromAgeAndSiteIndex(
			Double totalAge, Double siteIndex, Double yearsToBreastHeight, SiteIndexEquation siteCurve
	) {
		Double computedHeight = null;

		if (totalAge == null) {
			totalAge = getTotalAge();
		}
		if (siteIndex == null) {
			siteIndex = getSiteIndex();
		}
		if (yearsToBreastHeight == null) {
			yearsToBreastHeight = getYearsToBreastHeight();
		}
		if (siteCurve == null) {
			siteCurve = getSiteCurve();
		}

		if (totalAge != null && siteCurve != null) {

			var siteIndexTooLow = false;
			if (siteIndex == null || siteIndex < Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD) {

				siteIndexTooLow = true;
				logger.debug(
						"{}: site index {} is not defined or is less that the minimum threshold {}", this, siteIndex,
						Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD
				);
			}

			if (yearsToBreastHeight == null && !siteIndexTooLow) {

				try {
					yearsToBreastHeight = SiteTool.yearsToBreastHeight(siteCurve, siteIndex);
					Validate.isTrue(yearsToBreastHeight > 0);
				} catch (CommonCalculatorException e) {

					siteIndexTooLow = false;
					logger.error(
							"{}: CommonCalculatorException encountered in call SiteTool.yearsToBreastHeight({}, {}){}; not computing years-to-breast-height",
							this, siteCurve, siteIndex, e.getMessage() != null ? ": reason " + e.getMessage() : ""
					);
				}
			}

			if (!siteIndexTooLow && yearsToBreastHeight > 0) {
				try {
					computedHeight = SiteTool.ageAndSiteIndexToHeight(
							siteCurve, totalAge, SiteIndexAgeType.SI_AT_TOTAL, siteIndex, yearsToBreastHeight
					);
				} catch (CommonCalculatorException e) {
					logger.error(
							"{}: CommonCalculatorException encountered in call SiteTool.ageAndSiteIndexToHeight({}, {}, {}, {}, {}){}; not computing dominant height",
							this, siteCurve, totalAge, SiteIndexAgeType.SI_AT_TOTAL, siteIndex, yearsToBreastHeight,
							e.getMessage() != null ? ": reason " + e.getMessage() : ""
					);
				}
			} else {
				computedHeight = getDominantHeight();

				Layer layer = stand.getLayer();
				Polygon polygon = layer.getPolygon();

				polygon.disableProjectionsOfType(layer.determineProjectionType(polygon));

				PolygonMessage message;
				if (siteIndexTooLow) {
					message = new PolygonMessage.Builder().layer(layer)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.ERROR,
									PolygonMessageKind.LOW_SITE_INDEX_WARNING, siteIndex, this, "Dominant Height"
							).build();
				} else {
					message = new PolygonMessage.Builder().species(this)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.ERROR,
									PolygonMessageKind.MISSING_YEARS_TO_BREAST_HEIGHT
							).build();
				}

				// V7Int_AddProcessingMessage only adds the message if it has not already been added.
				polygon.addCheckedMessage(message);
			}
		}
		return computedHeight;
	}

	/**
	 * <b>V7Int_HtSIToAge</b>
	 * <p>
	 * Computes total age given dominant height and site index
	 * <p>
	 * <b>Remarks</b>
	 * <p>
	 * This routine is a wrapper to the SiteTool library that adds some additional business logic around computing age
	 * taking advantage of some information available to it that is not available in the SiteTool library.
	 * <p>
	 * These business rules are as follows (see IPSCB220.doc and refer to the section pertaining to polygon
	 * DCK/092G046/0247):
	 * <p>
	 * When Site Index returned by SINDEX is < 2.0m, then
	 * <ul>
	 * <li>set site index to NULL
	 * <li>return projected age as usual
	 * <li>return projected height as equal to input height
	 * <li>do not submit polygon to VRISTART or FIPSTART
	 * <li>set per hectare yields to null
	 * <li>issue an appropriate warning message
	 * </ul>
	 *
	 * @return as described, and <code>null</code> if the age could not be computed.
	 */
	public Double determineAgeFromDominantHeightAndSiteIndex() {

		Double computedAge = null;

		// Note that all calls to this method in VDYP7 take totalAge, dominantHeight and siteCurve
		// from the species, so 1380 - 1402 don't need to be implemented.

		if (dominantHeight != null && siteIndex != null && siteCurve != null) {

			var siteIndexTooLow = false;
			if (siteIndex < Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD) {

				siteIndexTooLow = true;
				logger.debug(
						"{}: site index {} is less that the minimum threshold {}", this, siteIndex,
						Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD
				);
			}

			if (!siteIndexTooLow && yearsToBreastHeight == null) {
				try {
					yearsToBreastHeight = SiteTool.yearsToBreastHeight(siteCurve, siteIndex);
					Validate.isTrue(yearsToBreastHeight > 0);

					logger.debug("{}: years-to-breast-height computed to be {}", this, yearsToBreastHeight);
				} catch (CommonCalculatorException e) {
					logger.error(
							"{}: CommonCalculatorException encountered in call SiteTool.yearsToBreastHeight({}, {}){}; not computing years-to-breast-height",
							this, siteCurve, siteIndex, e.getMessage() != null ? ": reason " + e.getMessage() : ""
					);
				}
			}

			if (!siteIndexTooLow && yearsToBreastHeight > 0) {
				try {
					computedAge = SiteTool.heightAndSiteIndexToAge(
							siteCurve, dominantHeight, SiteIndexAgeType.SI_AT_TOTAL, siteIndex, yearsToBreastHeight
					);
					logger.debug("{}: site index computed to be {}", this, siteIndex);
				} catch (CommonCalculatorException e) {
					logger.error(
							"{}: CommonCalculatorException encountered in call SiteTool.heightAndSiteIndexToAge({}, {}, {}, {}, {}){}; not computing Site Index",
							this, siteCurve, dominantHeight, SiteIndexAgeType.SI_AT_TOTAL, siteIndex,
							yearsToBreastHeight, e.getMessage() != null ? ": reason " + e.getMessage() : ""
					);
				}
			} else {
				computedAge = getTotalAge();

				Layer layer = stand.getLayer();
				Polygon polygon = layer.getPolygon();

				polygon.disableProjectionsOfType(layer.determineProjectionType(polygon));

				PolygonMessage message;
				if (siteIndex < Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD) {
					message = new PolygonMessage.Builder().species(this)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
									PolygonMessageKind.LOW_SITE_INDEX_WARNING, siteIndex, this, "Age"
							).build();
				} else {
					message = new PolygonMessage.Builder().species(this)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
									PolygonMessageKind.MISSING_YEARS_TO_BREAST_HEIGHT
							).build();
				}

				// V7Int_AddProcessingMessage only adds the message if it has not already been added.
				polygon.addCheckedMessage(message);
			}
		}
		return computedAge;
	}

	/**
	 * <b>V7Int_HtAgeToSI</b>
	 * <p>
	 * Computes Site Index from Height and Age
	 * <p>
	 * <b>Remarks</b>
	 * <p>
	 * This routine is a wrapper to the SiteTool library that adds some additional business logic around computing
	 * height taking advantage of some information available to it that is not available in the SiteTool library.
	 * <p>
	 * These business rules are as follows (see IPSCB220.doc and refer to the section pertaining to polygon
	 * DCK/092G046/0247):
	 * <p>
	 * When Site Index returned by SINDEX is < 2.0m, then:
	 * <ul>
	 * <li>set Site Index to NULL
	 * <li>return projected age as usual
	 * <li>return projected height as equal to input height
	 * <li>do not submit polygon to VRISTART or FIPSTART
	 * <li>set per Hectare yields to null
	 * <li>issue an appropriate warning message
	 * </ul>
	 */
	public Double determineSiteIndexFromDominantHeightAndAge() {

		Double computedSiteIndex = null;

		// Note that all calls to this method in VDYP7 take totalAge, dominantHeight and siteCurve
		// from the species, so 1128-1160 don't need to be implemented.

		if (totalAge != null && dominantHeight != null && siteCurve != null) {

			try {
				// VDYP7 holds fTotalAge and fDominantHeight as SWF32 (float); pass the float values so that SI
				// results that fall on a rounding boundary (for example 8.805) round as they do in VDYP7.
				computedSiteIndex = SiteTool.heightAndAgeToSiteIndex(
						siteCurve, (float) totalAge.doubleValue(), SiteIndexAgeType.SI_AT_TOTAL,
						(float) dominantHeight.doubleValue(), SiteIndexEstimationType.SI_EST_ITERATE
				);
				Validate.isTrue(computedSiteIndex > 0);
			} catch (CommonCalculatorException e) {
				logger.error(
						"{}: CommonCalculatorException encountered in call SiteTool.heightAndAgeToSiteIndex({}, {}, {}, {}, {}){}; not computing Site Index",
						this, siteCurve, totalAge, SiteIndexAgeType.SI_AT_TOTAL, dominantHeight,
						SiteIndexEstimationType.SI_EST_ITERATE,
						e.getMessage() != null ? ": reason " + e.getMessage() : ""
				);
			}

			if (computedSiteIndex == null || computedSiteIndex < Vdyp7Constants.LOW_SITE_INDEX_THRESHOLD) {

				Layer layer = stand.getLayer();
				Polygon polygon = layer.getPolygon();

				polygon.disableProjectionsOfType(layer.determineProjectionType(polygon));

				PolygonMessage message;
				if (computedSiteIndex != null) {
					message = new PolygonMessage.Builder().species(this)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
									PolygonMessageKind.LOW_SITE_INDEX_WARNING_2, computedSiteIndex
							).build();
					computedSiteIndex = null;
				} else {
					message = new PolygonMessage.Builder().species(this)
							.details(
									ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.WARNING,
									PolygonMessageKind.LOW_SITE_INDEX_WARNING_3
							).build();
				}

				polygon.addCheckedMessage(message);
			}
		}

		return computedSiteIndex;
	}

	/**
	 * @return true iff this species is the most
	 */
	public boolean isDominantSpecies() {
		return getStand().getSpeciesByPercent().get(0).equals(this);
	}

	public static class ByIncreasingNameComparator implements Comparator<Species> {
		@Override
		public int compare(Species o1, Species o2) {
			return o1.getSpeciesCode().compareTo(o2.getSpeciesCode());
		}
	}

	public static class ByDecreasingPercentageComparator implements Comparator<Species> {

		@Override
		public int compare(Species o1, Species o2) {
			if (o1.getSpeciesPercent() < o2.getSpeciesPercent()) {
				return 1;
			} else if (o1.getSpeciesPercent() > o2.getSpeciesPercent()) {
				return -1;
			} else {
				return o1.getSpeciesCode().compareTo(o2.getSpeciesCode());
			}
		}
	}

	/**
	 * Sorts species by decreasing percentage, treating values within 0.001 of each other as equal. Equal elements
	 * preserve their insertion order when used with a stable sort.
	 */
	public static class ByDecreasingPercentageStableComparator implements Comparator<Species> {

		private static final double SIGNIFICANT = 0.001;

		@Override
		public int compare(Species o1, Species o2) {
			double diff = o1.getSpeciesPercent() - o2.getSpeciesPercent();
			if (Math.abs(diff) > SIGNIFICANT) {
				return diff < 0 ? 1 : -1;
			}
			return 0;
		}
	}

	public static class ByDecreasingPercentageInStandComparator implements Comparator<Species> {

		@Override
		public int compare(Species o1, Species o2) {
			if (o1.getSpeciesPercent() < o2.getSpeciesPercent()) {
				return 1;
			} else if (o1.getSpeciesPercent() > o2.getSpeciesPercent()) {
				return -1;
			} else {
				return o1.getStandSuppliedOrderIndex() - o2.getStandSuppliedOrderIndex();
			}
		}
	}

	@Override
	public boolean equals(Object o) {
		if (o instanceof Species that) {
			return compareTo(that) == 0;
		} else {
			return false;
		}
	}

	@Override
	public int hashCode() {
		return stand.hashCode() * 17 + speciesCode.hashCode();
	}

	@Override
	public int compareTo(Species that) {
		int standComparisonResult = this.stand.compareTo(that.stand);
		if (standComparisonResult == 0) {
			return this.speciesCode.compareTo(that.speciesCode);
		} else {
			return standComparisonResult;
		}
	}

	@Override
	public String toString() {
		return stand.toString() + " " + speciesCode;
	}

	private static final String NOT_AVAILABLE = "N/A";

	/**
	 * Produce a one-line description of this species.
	 * <p>
	 * equivalent to: vdyp7intdebug.c - V7Int_LogStandComponent (the description of a single species). The species code
	 * is two characters wide for a species group (SP0) and three for an SP64 species (V7EXT_MAX_LEN_SP0 and
	 * V7EXT_MAX_LEN_SP64), followed by the VDYP7 fields (percent, age, height and site curve). The site index, breast
	 * height values and supplied values are appended after the VDYP7 fields. A missing value is shown as "N/A" and a
	 * missing site curve as the value of {@link SiteIndexEquation#SI_NO_EQUATION}.
	 *
	 * @return the detailed description of this species
	 */
	public String toDetailedString() {
		boolean isSpeciesGroup = stand != null && stand.getSpeciesGroup() == this;
		// V7EXT_MAX_LEN_SP0 is 2 and V7EXT_MAX_LEN_SP64 is 3
		String codeAndPercentFormat = isSpeciesGroup ? "%-2s %.1f%%" : "%-3s %.1f%%";

		var sb = new StringBuilder();

		// V7Int_LogStandComponent fields
		sb.append(String.format(Locale.ROOT, codeAndPercentFormat, speciesCode, speciesPercent));
		sb.append(", Age ").append(formatDetail("%-6.1f", 6, totalAge));
		sb.append(", Ht ").append(formatDetail("%-5.1f", 5, dominantHeight));
		sb.append(", SC ").append(
				String.format(
						Locale.ROOT, "%-3d", (siteCurve == null ? SiteIndexEquation.SI_NO_EQUATION : siteCurve).n()
				)
		);

		// Fuller species details, not part of the VDYP7 output
		sb.append(", SI ").append(formatDetail("%.2f", 0, siteIndex));
		sb.append(", BHA ").append(formatDetail("%-6.1f", 6, ageAtBreastHeight));
		sb.append(", YTBH ").append(formatDetail("%-4.1f", 4, yearsToBreastHeight));
		sb.append(", Supplied Age ").append(formatDetail("%.1f", 0, suppliedTotalAge));
		sb.append(", Ht ").append(formatDetail("%.1f", 0, suppliedDominantHeight));
		sb.append(", SI ").append(formatDetail("%.2f", 0, suppliedSiteIndex));

		return sb.toString();
	}

	/**
	 * Format a value, or show "N/A" right-padded to <code>width</code> when it is missing.
	 */
	private static String formatDetail(String format, int width, Double value) {
		if (value != null) {
			return String.format(Locale.ROOT, format, value);
		} else {
			return StringUtils.rightPad(NOT_AVAILABLE, width);
		}
	}
}
