package ca.bc.gov.nrs.vdyp.application;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class BinaryMetadataItemTest {

	private static List<BinaryMetadataItem> loggedAt(MetadataLevel level) {
		return Arrays.stream(BinaryMetadataItem.values()).filter(i -> i.isLoggedAt(level)).toList();
	}

	@Test
	void testNoneLogsBinaryNameOnly() {
		assertThat(loggedAt(MetadataLevel.NONE), contains(BinaryMetadataItem.BINARY_NAME));
	}

	@Test
	void testVersionLogsShortVersionOnly() {
		assertThat(loggedAt(MetadataLevel.VERSION), contains(BinaryMetadataItem.VERSION_SHORT));
	}

	@Test
	void testMinIdentMatchesVdyp7Table() {
		assertThat(
				loggedAt(MetadataLevel.MIN_IDENT),
				containsInAnyOrder(
						BinaryMetadataItem.BINARY_NAME, BinaryMetadataItem.BINARY_TYPE,
						BinaryMetadataItem.VERSION_DOT_NOTATION, BinaryMetadataItem.VERSION_FULL,
						BinaryMetadataItem.VCS_BRANCH, BinaryMetadataItem.VCS_COMMIT_ID,
						BinaryMetadataItem.VCS_COMMIT_TIMESTAMP, BinaryMetadataItem.COMPILER_SUITE,
						BinaryMetadataItem.COMPILER_BUILD_CONFIG, BinaryMetadataItem.TARGET_OS
				)
		);
	}

	@Test
	void testMainMatchesVdyp7Table() {
		assertThat(
				loggedAt(MetadataLevel.MAIN),
				containsInAnyOrder(
						BinaryMetadataItem.BINARY_NAME, BinaryMetadataItem.BINARY_TYPE,
						BinaryMetadataItem.VERSION_DOT_NOTATION, BinaryMetadataItem.VERSION_FULL,
						BinaryMetadataItem.VERSION_DATE_YYYY_MON_DD, BinaryMetadataItem.COPYRIGHT_FULL,
						BinaryMetadataItem.VCS_SYSTEM_SPEC, BinaryMetadataItem.VCS_BRANCH,
						BinaryMetadataItem.VCS_COMMIT_ID, BinaryMetadataItem.VCS_COMMIT_TIMESTAMP,
						BinaryMetadataItem.COMPILER_SUITE, BinaryMetadataItem.COMPILER_BUILD_CONFIG,
						BinaryMetadataItem.TARGET_OS, BinaryMetadataItem.BUILD_MACHINE,
						BinaryMetadataItem.BUILD_TIMESTAMP
				)
		);
	}

	@Test
	void testAllLogsEveryItem() {
		assertThat(loggedAt(MetadataLevel.ALL), contains(BinaryMetadataItem.values()));
	}

	@Test
	void testMaxLabelLength() {
		// binMeta_VERSION_DATE_YYYY_MONTH_DD and "Version Control System"
		assertThat(BinaryMetadataItem.maxLabelLength(false), is(34));
		assertThat(BinaryMetadataItem.maxLabelLength(true), is(22));
	}

	@Test
	void testLabels() {
		assertThat(BinaryMetadataItem.VERSION_SHORT.getLabel(false), is("binMeta_VERSION_SHORT"));
		assertThat(BinaryMetadataItem.VERSION_SHORT.getLabel(true), is("Version (Short)"));
	}

	@Test
	void testEveryValueIsNonNull() {
		var component = new VdypComponent();
		for (var item : BinaryMetadataItem.values()) {
			assertThat(item.name(), item.getValue(component), notNullValue());
		}
		assertThat(BinaryMetadataItem.VERSION_INCR_STR.getValue(component), is("a"));
	}
}
