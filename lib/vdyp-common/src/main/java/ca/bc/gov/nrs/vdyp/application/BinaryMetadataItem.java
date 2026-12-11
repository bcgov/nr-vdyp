package ca.bc.gov.nrs.vdyp.application;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;

/**
 * The items of compile time metadata a component can report. Equivalent of the VDYP7 enumeration
 * 'IntEnumBinaryMetaData' in binary_metadata.h, with the levels at which each item is logged from 'metadataToLog' in
 * console_metadata.c. The labels are this implementation's own; they are not the VDYP7 labels. One level differs from
 * VDYP7: the VERSION level logs the dot notation version (for example 1.3.0.0) instead of the short version.
 * <p>
 * The order of the constants matches the VDYP7 enumeration, which is the order in which the items are logged.
 */
public enum BinaryMetadataItem {
	// @formatter:off
	//                                                                                                                NONE   VERSION MIN_ID MAIN  ALL
	BINARY_NAME("Binary Name", c -> c.RESOURCE_BINARY_NAME,                                                             true,  false, true,  true,  true),
	BINARY_TYPE("Binary Type", c -> c.RESOURCE_BINARY_TYPE,                                                             false, false, true,  true,  true),
	VERSION_DOT_NOTATION("Version (Dot Notation)", c -> c.RESOURCE_VERSION_DOT,                                         false, true,  true,  true,  true),
	VERSION_CSV_NOTATION("Version (CSV Notation)", c -> c.RESOURCE_VERSION_CSV,                                         false, false, false, false, true),
	VERSION_FULL("Version (Full)", c -> c.RESOURCE_FULL_VERSION,                                                        false, false, true,  true,  true),
	VERSION_SHORT("Version (Short)", c -> c.RESOURCE_SHORT_VERSION,                                                     false, false, false, false, true),
	VERSION_MAJOR_NUM("Version (Major)", c -> c.RESOURCE_VERSION_MAJOR_NUM,                                             false, false, false, false, true),
	VERSION_MINOR_NUM("Version (Minor)", c -> c.RESOURCE_VERSION_MINOR_NUM,                                             false, false, false, false, true),
	VERSION_INCR_NUM("Version (Incr)", c -> c.RESOURCE_VERSION_INCR_NUM,                                                false, false, false, false, true),
	VERSION_INCR_STR("Version (Incr Letter)", BinaryMetadataItem::incrementString,                                      false, false, false, false, true),
	VERSION_BUILD_NUM("Version (Build)", c -> c.RESOURCE_VERSION_BUILD_NUM,                                             false, false, false, false, true),
	VERSION_DATE_YYYY_MM_DD("Version Date (YYYY-MM-DD)", c -> c.RESOURCE_VERSION_DATE_YYYY_MM_DD,                       false, false, false, false, true),
	VERSION_DATE_YYYY_MON_DD("Version Date (YYYY-Mon-DD)", c -> c.RESOURCE_VERSION_DATE_YYYY_MON_DD,                    false, false, false, true,  true),
	VERSION_DATE_YYYY_MONTH_DD("Version Date (YYYY-Month-DD)", c -> c.RESOURCE_VERSION_DATE_YYYY_MONTH_DD,              false, false, false, false, true),
	VERSION_DATE_YYYY("Version Year", c -> c.RESOURCE_VERSION_YYYY,                                                     false, false, false, false, true),
	VERSION_DATE_MM("Version Month (MM)", c -> c.RESOURCE_VERSION_MM,                                                   false, false, false, false, true),
	VERSION_DATE_MON("Version Month (Mon)", c -> c.RESOURCE_VERSION_MON,                                                false, false, false, false, true),
	VERSION_DATE_MONTH("Version Month (Name)", c -> c.RESOURCE_VERSION_MONTH,                                           false, false, false, false, true),
	VERSION_DATE_DD("Version Day", c -> c.RESOURCE_VERSION_DD,                                                          false, false, false, false, true),
	COPYRIGHT_FULL("Copyright", c -> c.RESOURCE_COPYRIGHT_FULL,                                                         false, false, false, true,  true),
	COPYRIGHT_YEARS("Copyright (Years)", c -> c.RESOURCE_COPYRIGHT_START_YEAR + " - " + c.RESOURCE_COPYRIGHT_END_YEAR,   false, false, false, false, true),
	COPYRIGHT_HOLDER("Copyright (Holder)", c -> c.RESOURCE_COPYRIGHT_HOLDER,                                            false, false, false, false, true),
	COPYRIGHT_YEAR_START("Copyright (Start)", c -> c.RESOURCE_COPYRIGHT_START_YEAR,                                     false, false, false, false, true),
	COPYRIGHT_YEAR_END("Copyright (End)", c -> c.RESOURCE_COPYRIGHT_END_YEAR,                                           false, false, false, false, true),
	VCS_SYSTEM_SPEC("Version Control System", c -> c.RESOURCE_VCS_SYSTEM_SPEC,                                          false, false, false, true,  true),
	VCS_SYSTEM("VCS Name", c -> c.RESOURCE_VCS_SYSTEM,                                                                  false, false, false, false, true),
	VCS_VERSION("VCS Version", c -> c.RESOURCE_VCS_VERSION,                                                             false, false, false, false, true),
	VCS_BRANCH("VCS Branch", c -> c.RESOURCE_VCS_BRANCH,                                                                false, false, true,  true,  true),
	VCS_COMMIT_ID("VCS Commit ID", c -> c.RESOURCE_VCS_COMMIT_REF,                                                      false, false, true,  true,  true),
	VCS_COMMIT_TIMESTAMP("VCS Commit Timestamp", c -> c.RESOURCE_VCS_COMMIT_DATE,                                       false, false, true,  true,  true),
	COMPILER_SUITE("Compiler", c -> c.RESOURCE_BLD_COMPILER,                                                            false, false, true,  true,  true),
	COMPILER_VERSION("Compiler Version", c -> c.RESOURCE_BLD_COMPILER_VER,                                              false, false, false, false, true),
	COMPILER_BUILD_CONFIG("Build Config", c -> c.RESOURCE_BLD_CONFIG,                                                   false, false, true,  true,  true),
	TARGET_OS("Target OS", c -> c.RESOURCE_TARGET_OS,                                                                   false, false, true,  true,  true),
	TARGET_CPU("Target CPU", c -> c.RESOURCE_TARGET_ARCH,                                                               false, false, false, false, true),
	BUILD_MACHINE("Build Machine", c -> c.RESOURCE_BLD_MACHINE,                                                         false, false, false, true,  true),
	BUILD_TIMESTAMP("Build Timestamp", c -> c.RESOURCE_COMPILE_TIMESTAMP,                                               false, false, false, true,  true),
	BUILD_DATE("Build Date", c -> c.RESOURCE_COMPILE_DATE,                                                              false, false, false, false, true),
	BUILD_TIME("Build Time", c -> c.RESOURCE_COMPILE_TIME,                                                              false, false, false, false, true);
	// @formatter:on

	private final String label;
	private final Function<VdypComponent, String> valueGetter;
	private final Set<MetadataLevel> loggedAt;

	BinaryMetadataItem(
			String label, Function<VdypComponent, String> valueGetter, boolean none, boolean version, boolean minIdent,
			boolean main, boolean all
	) {
		this.label = label;
		this.valueGetter = valueGetter;
		this.loggedAt = EnumSet.noneOf(MetadataLevel.class);
		if (none)
			loggedAt.add(MetadataLevel.NONE);
		if (version)
			loggedAt.add(MetadataLevel.VERSION);
		if (minIdent)
			loggedAt.add(MetadataLevel.MIN_IDENT);
		if (main)
			loggedAt.add(MetadataLevel.MAIN);
		if (all)
			loggedAt.add(MetadataLevel.ALL);
	}

	/**
	 * @return the label shown in front of this item's value
	 */
	public String getLabel() {
		return label;
	}

	/**
	 * Equivalent of VDYP7 'Console_IsLoggingMetadataItem'.
	 *
	 * @param level the amount of metadata requested
	 * @return true if this item is logged at the given level
	 */
	public boolean isLoggedAt(MetadataLevel level) {
		return loggedAt.contains(level);
	}

	/**
	 * Retrieve the value of this item for a component. Like the VDYP7 'GetMetadataValueFunc' routines, this never
	 * returns null.
	 *
	 * @param component the component whose metadata is requested
	 * @return the value of this item, or an empty string if the component does not define it
	 */
	public String getValue(VdypComponent component) {
		String value = valueGetter.apply(component);
		return value == null ? "" : value;
	}

	/**
	 * Equivalent of VDYP7 'binMetadata_MetadataLabelMaxLen'.
	 *
	 * @return the length of the longest label of all items
	 */
	public static int maxLabelLength() {
		return Arrays.stream(values()).mapToInt(i -> i.getLabel().length()).max().orElse(0);
	}

	private static String incrementString(VdypComponent component) {
		// Matches RESOURCE_SHORT_VERSION, where VERSION_INC 0 is shown as "a".
		return Character.toString('a' + Integer.parseInt(component.RESOURCE_VERSION_INCR_NUM));
	}
}
