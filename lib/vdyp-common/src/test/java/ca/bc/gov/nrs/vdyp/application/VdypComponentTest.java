package ca.bc.gov.nrs.vdyp.application;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.arrayContaining;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyArray;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class VdypComponentTest {

	@Test
	void testLoadProperties() {
		var unit = new VdypComponent();

		assertThat(unit.RESOURCE_COMMENTS, notNullValue());
		assertThat(unit.RESOURCE_COMPANY_NAME, notNullValue());
		assertThat(unit.RESOURCE_VERSION_CSV, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DOT, notNullValue());
		assertThat(unit.RESOURCE_VERSION_FMT, notNullValue());
		assertThat(unit.RESOURCE_SHORT_VERSION, notNullValue());
		assertThat(unit.RESOURCE_FULL_VERSION, notNullValue());
		assertThat(unit.RESOURCE_FULL_VERSION_ABBRV, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DATE, notNullValue());
		assertThat(unit.RESOURCE_VERSION_YYYY, notNullValue());
		assertThat(unit.RESOURCE_VERSION_MM, notNullValue());
		assertThat(unit.RESOURCE_VERSION_MON, notNullValue());
		assertThat(unit.RESOURCE_VERSION_MONTH, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DD, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DATE_YYYY_MM_DD, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DATE_YYYY_MON_DD, notNullValue());
		assertThat(unit.RESOURCE_VERSION_DATE_YYYY_MONTH_DD, notNullValue());
		assertThat(unit.RESOURCE_VERSION_MAJOR_NUM, notNullValue());
		assertThat(unit.RESOURCE_VERSION_MINOR_NUM, notNullValue());
		assertThat(unit.RESOURCE_VERSION_INCR_NUM, notNullValue());
		assertThat(unit.RESOURCE_VERSION_BUILD_NUM, notNullValue());
		assertThat(unit.RESOURCE_FILE_DESCRIPTION, notNullValue());
		assertThat(unit.RESOURCE_FILE_VERSION, notNullValue());
		assertThat(unit.RESOURCE_LEGAL_COPYRIGHT, notNullValue());
		assertThat(unit.RESOURCE_COPYRIGHT_START_YEAR, notNullValue());
		assertThat(unit.RESOURCE_COPYRIGHT_END_YEAR, notNullValue());
		assertThat(unit.RESOURCE_COPYRIGHT_HOLDER, notNullValue());
		assertThat(unit.RESOURCE_COPYRIGHT_FULL, notNullValue());
		assertThat(unit.RESOURCE_LEGAL_TRADEMARKS, notNullValue());
		assertThat(unit.RESOURCE_BINARY_NAME, notNullValue());
		assertThat(unit.RESOURCE_BINARY_TYPE, notNullValue());
		assertThat(unit.RESOURCE_ORIG_FILENAME, notNullValue());
		assertThat(unit.RESOURCE_PRIVATE_BUILD, notNullValue());
		assertThat(unit.RESOURCE_PRODUCT_NAME, notNullValue());
		assertThat(unit.RESOURCE_PRODUCT_VERSION, notNullValue());
		assertThat(unit.RESOURCE_SPECIAL_BUILD, notNullValue());
		assertThat(unit.RESOURCE_VCS_SYSTEM_SPEC, notNullValue());
		assertThat(unit.RESOURCE_VCS_SYSTEM, notNullValue());
		assertThat(unit.RESOURCE_VCS_VERSION, notNullValue());
		assertThat(unit.RESOURCE_VCS, notNullValue());
		assertThat(unit.RESOURCE_VCS_BRANCH, notNullValue());
		assertThat(unit.RESOURCE_VCS_COMMIT_REF, notNullValue());
		assertThat(unit.RESOURCE_VCS_COMMIT_AUTHOR, notNullValue());
		assertThat(unit.RESOURCE_VCS_COMMIT_DATE, notNullValue());
		assertThat(unit.RESOURCE_BLD_MACHINE, notNullValue());
		assertThat(unit.RESOURCE_BLD_COMPILER, notNullValue());
		assertThat(unit.RESOURCE_BLD_COMPILER_VER, notNullValue());
		assertThat(unit.RESOURCE_BLD_COMPILER_SPEC, notNullValue());
		assertThat(unit.RESOURCE_BLD_CONFIG, notNullValue());
		assertThat(unit.RESOURCE_TARGET_OS, notNullValue());
		assertThat(unit.RESOURCE_TARGET_ARCH, notNullValue());
		assertThat(unit.RESOURCE_TARGET_ENV, notNullValue());
		assertThat(unit.RESOURCE_COMPILE_TIMESTAMP, notNullValue());
		assertThat(unit.RESOURCE_COMPILE_DATE, notNullValue());
		assertThat(unit.RESOURCE_COMPILE_TIME, notNullValue());
		assertThat(unit.AVERSION, notNullValue());
	}

	@Test
	void testLoadModuleResource() {
		// Written from lib/metadata/component.properties by the lib parent POM.
		var unit = new VdypComponent("META-INF/vdyp/vdyp-common/component.properties");

		assertThat(unit.RESOURCE_BINARY_NAME, is("vdyp-common"));
		assertThat(unit.RESOURCE_SHORT_VERSION, matchesPattern("\\d+, \\d+[a-z]"));
		assertThat(unit.RESOURCE_VERSION_YYYY, matchesPattern("\\d{4}"));
		assertThat(unit.RESOURCE_COPYRIGHT_END_YEAR, is(unit.RESOURCE_VERSION_YYYY));
	}

	@Test
	void testVersionAndDateFromSingleProperties() {
		var unit = new VdypComponent("META-INF/vdyp/test-module/component.properties");

		assertThat(unit.RESOURCE_VERSION_MAJOR_NUM, is("9"));
		assertThat(unit.RESOURCE_VERSION_MINOR_NUM, is("4"));
		assertThat(unit.RESOURCE_VERSION_INCR_NUM, is("2"));
		assertThat(unit.RESOURCE_SHORT_VERSION, is("9, 4c"));
		assertThat(unit.RESOURCE_VERSION_DOT, is("9.4.2.17"));
		assertThat(unit.RESOURCE_VERSION_DATE, is("2026-Mar-05"));
		assertThat(unit.RESOURCE_VERSION_MM, is("03"));
		assertThat(unit.RESOURCE_COPYRIGHT_END_YEAR, is("2026"));
	}

	@Test
	void testSplitVersion() {
		assertThat(VdypComponent.splitVersion("1.3.0"), arrayContaining("1", "3", "0"));
		assertThat(VdypComponent.splitVersion("1.3.0-SNAPSHOT"), arrayContaining("1", "3", "0"));
		assertThat(VdypComponent.splitVersion("2"), arrayContaining("2", "0", "0"));
		assertThat(VdypComponent.splitVersion("2.1"), arrayContaining("2", "1", "0"));
		assertThat(VdypComponent.splitVersion("${project.version}"), emptyArray());
		assertThat(VdypComponent.splitVersion(null), emptyArray());
		assertThat(VdypComponent.splitVersion("1.3."), arrayContaining("1", "3", "0"));
		assertThat(VdypComponent.splitVersion("10.20.30.40"), arrayContaining("10", "20", "30"));
		// A long run of digits and dots is handled in linear time.
		assertThat(VdypComponent.splitVersion("1".repeat(50_000) + ".".repeat(50_000))[1], is("0"));
	}

	@Test
	void testSplitDate() {
		assertThat(VdypComponent.splitDate("2026-03-05T17:04:00Z"), arrayContaining("2026", "3", "05"));
		assertThat(VdypComponent.splitDate("2026-12-10"), arrayContaining("2026", "12", "10"));
		assertThat(VdypComponent.splitDate("${maven.build.timestamp}"), emptyArray());
		assertThat(VdypComponent.splitDate(null), emptyArray());
		assertThat(VdypComponent.splitDate("2026-3-05"), emptyArray());
	}

	@Test
	void testMissingNamedResource() {
		var ex = assertThrows(IllegalStateException.class, () -> new VdypComponent("META-INF/vdyp/missing.properties"));

		assertThat(ex.getMessage(), containsString("META-INF/vdyp/missing.properties"));
	}

}
