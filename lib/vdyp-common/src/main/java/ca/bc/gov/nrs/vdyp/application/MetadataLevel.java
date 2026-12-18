package ca.bc.gov.nrs.vdyp.application;

/**
 * How much compile time metadata to log. Port of the VDYP7 enumeration 'enumMetadataToDump' (metaToDump_...), selected
 * in VDYP7Console by the '-metadata' command line option.
 */
public enum MetadataLevel {
	/** metaToDump_NONE */
	NONE,
	/** metaToDump_VERSION, the VDYP7Console default */
	VERSION,
	/** metaToDump_MIN_IDENT */
	MIN_IDENT,
	/** metaToDump_MAIN */
	MAIN,
	/** metaToDump_ALL */
	ALL
}
