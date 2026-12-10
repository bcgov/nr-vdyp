package ca.bc.gov.nrs.vdyp.application;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;

/**
 * The items of compile time metadata a component can report. Port of the VDYP7 enumeration 'IntEnumBinaryMetaData'
 * (binMeta_...) in binary_metadata.h, with the labels from 'metaDataLabels' in binary_metadata.c and the levels at
 * which each item is logged from 'metadataToLog' in console_metadata.c.
 * <p>
 * The order of the constants matches the VDYP7 enumeration, which is the order in which the items are logged.
 */
public enum BinaryMetadataItem {
	// @formatter:off
	//                                                                                                                     NONE   VERSION MIN_ID MAIN  ALL
	BINARY_NAME("binMeta_BINARY_NAME", "Binary Name", c -> c.RESOURCE_BINARY_NAME,                                          true,  false, true,  true,  true),
	BINARY_TYPE("binMeta_BINARY_TYPE", "Binary Type", c -> c.RESOURCE_BINARY_TYPE,                                          false, false, true,  true,  true),
	VERSION_DOT_NOTATION("binMeta_VERSION_DOT_NOTATION", "Version (Dot Notation)", c -> c.RESOURCE_VERSION_DOT,             false, false, true,  true,  true),
	VERSION_CSV_NOTATION("binMeta_VERSION_CSV_NOTATION", "Version (CSV Notation)", c -> c.RESOURCE_VERSION_CSV,             false, false, false, false, true),
	VERSION_FULL("binMeta_VERSION_FULL", "Version (Full)", c -> c.RESOURCE_FULL_VERSION,                                    false, false, true,  true,  true),
	VERSION_SHORT("binMeta_VERSION_SHORT", "Version (Short)", c -> c.RESOURCE_SHORT_VERSION,                                false, true,  false, false, true),
	VERSION_MAJOR_NUM("binMeta_VERSION_MAJOR_NUM", "Version (Major)", c -> c.RESOURCE_VERSION_MAJOR_NUM,                    false, false, false, false, true),
	VERSION_MINOR_NUM("binMeta_VERSION_MINOR_NUM", "Version (Minor)", c -> c.RESOURCE_VERSION_MINOR_NUM,                    false, false, false, false, true),
	VERSION_INCR_NUM("binMeta_VERSION_INCR_NUM", "Version (Incr)", c -> c.RESOURCE_VERSION_INCR_NUM,                        false, false, false, false, true),
	VERSION_INCR_STR("binMeta_VERSION_INCR_STR", "Version (Incr)", BinaryMetadataItem::incrementString,                     false, false, false, false, true),
	VERSION_BUILD_NUM("binMeta_VERSION_BUILD_NUM", "Version (Build)", c -> c.RESOURCE_VERSION_BUILD_NUM,                    false, false, false, false, true),
	VERSION_DATE_YYYY_MM_DD("binMeta_VERSION_DATE_YYYY_MM_DD", Labels.VERSION_DATE, c -> c.RESOURCE_VERSION_DATE_YYYY_MM_DD,   false, false, false, false, true),
	VERSION_DATE_YYYY_MON_DD("binMeta_VERSION_DATE_YYYY_MON_DD", Labels.VERSION_DATE, c -> c.RESOURCE_VERSION_DATE_YYYY_MON_DD, false, false, false, true, true),
	VERSION_DATE_YYYY_MONTH_DD("binMeta_VERSION_DATE_YYYY_MONTH_DD", Labels.VERSION_DATE, c -> c.RESOURCE_VERSION_DATE_YYYY_MONTH_DD, false, false, false, false, true),
	VERSION_DATE_YYYY("binMeta_VERSION_DATE_YYYY", "Version (Year)", c -> c.RESOURCE_VERSION_YYYY,                          false, false, false, false, true),
	VERSION_DATE_MM("binMeta_VERSION_DATE_MM", Labels.VERSION_MONTH, c -> c.RESOURCE_VERSION_MM,                               false, false, false, false, true),
	VERSION_DATE_MON("binMeta_VERSION_DATE_MON", Labels.VERSION_MONTH, c -> c.RESOURCE_VERSION_MON,                            false, false, false, false, true),
	VERSION_DATE_MONTH("binMeta_VERSION_DATE_MONTH", Labels.VERSION_MONTH, c -> c.RESOURCE_VERSION_MONTH,                      false, false, false, false, true),
	VERSION_DATE_DD("binMeta_VERSION_DATE_DD", "Version (Day)", c -> c.RESOURCE_VERSION_DD,                                 false, false, false, false, true),
	COPYRIGHT_FULL("binMeta_COPYRIGHT_FULL", "Copyright", c -> c.RESOURCE_COPYRIGHT_FULL,                                   false, false, false, true,  true),
	COPYRIGHT_YEARS("binMeta_COPYRIGHT_YEARS", "Copyright (Years)", c -> c.RESOURCE_COPYRIGHT_START_YEAR + " - " + c.RESOURCE_COPYRIGHT_END_YEAR, false, false, false, false, true),
	COPYRIGHT_HOLDER("binMeta_COPYRIGHT_HOLDER", "Copyright (Holder)", c -> c.RESOURCE_COPYRIGHT_HOLDER,                    false, false, false, false, true),
	COPYRIGHT_YEAR_START("binMeta_COPYRIGHT_YEAR_START", "Copyright (Start)", c -> c.RESOURCE_COPYRIGHT_START_YEAR,         false, false, false, false, true),
	COPYRIGHT_YEAR_END("binMeta_COPYRIGHT_YEAR_END", "Copyright (End)", c -> c.RESOURCE_COPYRIGHT_END_YEAR,                 false, false, false, false, true),
	VCS_SYSTEM_SPEC("binMeta_VCS_SYSTEM_SPEC", "Version Control System", c -> c.RESOURCE_VCS_SYSTEM_SPEC,                   false, false, false, true,  true),
	VCS_SYSTEM("binMeta_VCS_SYSTEM", "Version Control System", c -> c.RESOURCE_VCS_SYSTEM,                                  false, false, false, false, true),
	VCS_VERSION("binMeta_VCS_VERSION", "VCS Version", c -> c.RESOURCE_VCS_VERSION,                                          false, false, false, false, true),
	VCS_BRANCH("binMeta_VCS_BRANCH", "VCS Branch", c -> c.RESOURCE_VCS_BRANCH,                                              false, false, true,  true,  true),
	VCS_COMMIT_ID("binMeta_VCS_COMMIT_ID", "VCS Commit ID", c -> c.RESOURCE_VCS_COMMIT_REF,                                 false, false, true,  true,  true),
	// The VDYP7 label is misspelled; it is kept so that the output matches VDYP7.
	VCS_COMMIT_TIMESTAMP("binMeta_VCS_COMMIT_TIMESTRAMP", "VCS Commit Timestamp", c -> c.RESOURCE_VCS_COMMIT_DATE,          false, false, true,  true,  true),
	// The VDYP7 label is misspelled; it is kept so that the output matches VDYP7.
	COMPILER_SUITE("binMeta_COMPILER_SUITE", "Comnpiler", c -> c.RESOURCE_BLD_COMPILER,                                     false, false, true,  true,  true),
	COMPILER_VERSION("binMeta_COMPILER_VERSION", "Compiler Version", c -> c.RESOURCE_BLD_COMPILER_VER,                      false, false, false, false, true),
	COMPILER_BUILD_CONFIG("binMeta_COMPILER_BUILD_CONFIG", "Build Config", c -> c.RESOURCE_BLD_CONFIG,                      false, false, true,  true,  true),
	TARGET_OS("binMeta_TARGET_OS", "Target OS", c -> c.RESOURCE_TARGET_OS,                                                  false, false, true,  true,  true),
	TARGET_CPU("binMeta_TARGET_CPU", "Target CPU", c -> c.RESOURCE_TARGET_ARCH,                                             false, false, false, false, true),
	BUILD_MACHINE("binMeta_BUILD_MACHINE", "Build Machine", c -> c.RESOURCE_BLD_MACHINE,                                    false, false, false, true,  true),
	// The VDYP7 label is misspelled; it is kept so that the output matches VDYP7.
	BUILD_TIMESTAMP("binMeta_BUILD_TTIMESTAMP", "Build Timestamp", c -> c.RESOURCE_COMPILE_TIMESTAMP,                       false, false, false, true,  true),
	BUILD_DATE("binMeta_BUILD_DATE", "Build Date", c -> c.RESOURCE_COMPILE_DATE,                                            false, false, false, false, true),
	BUILD_TIME("binMeta_BUILD_TIME", "Build Time", c -> c.RESOURCE_COMPILE_TIME,                                            false, false, false, false, true);
	// @formatter:on

	private final String enumLabel;
	private final String humanReadableLabel;
	private final Function<VdypComponent, String> valueGetter;
	private final Set<MetadataLevel> loggedAt;

	/**
	 * Human readable labels that several items share. They are in a nested class because the enum constants above
	 * cannot refer to a static field of the enum declared after them.
	 */
	private static final class Labels {
		static final String VERSION_DATE = "Version (Date)";
		static final String VERSION_MONTH = "Version (Month)";

		private Labels() {
		}
	}

	BinaryMetadataItem(
			String enumLabel, String humanReadableLabel, Function<VdypComponent, String> valueGetter, boolean none,
			boolean version, boolean minIdent, boolean main, boolean all
	) {
		this.enumLabel = enumLabel;
		this.humanReadableLabel = humanReadableLabel;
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
	 * Port of VDYP7 'binMetadata_EnumToLabel'.
	 *
	 * @param humanReadable if true, the human readable label; otherwise the VDYP7 enumeration name
	 * @return the label of this item
	 */
	public String getLabel(boolean humanReadable) {
		return humanReadable ? humanReadableLabel : enumLabel;
	}

	/**
	 * Port of VDYP7 'Console_IsLoggingMetadataItem'.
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
	 * Port of VDYP7 'binMetadata_MetadataLabelMaxLen'.
	 *
	 * @param humanReadable which of the two labels to measure
	 * @return the length of the longest label of all items
	 */
	public static int maxLabelLength(boolean humanReadable) {
		return Arrays.stream(values()).mapToInt(i -> i.getLabel(humanReadable).length()).max().orElse(0);
	}

	private static String incrementString(VdypComponent component) {
		// Matches RESOURCE_SHORT_VERSION, where VERSION_INC 0 is shown as "a".
		return Character.toString('a' + Integer.parseInt(component.RESOURCE_VERSION_INCR_NUM));
	}
}
