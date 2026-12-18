package ca.bc.gov.nrs.vdyp.ecore.projection;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import ca.bc.gov.nrs.vdyp.application.MetadataLevel;
import ca.bc.gov.nrs.vdyp.application.VdypComponent;

class ApplicationMetadataTest {

	private static final List<String> MODULES = List.of(
			"vdyp-extended-core", "vdyp-common", "vdyp-back", "vdyp-fip", "vdyp-forward", "vdyp-vri", "vdyp-si32",
			"vdyp-sindex"
	);

	@Test
	void testDefaultComponentsReadTheirOwnModuleResource() {
		var components = ApplicationMetadata.defaultComponents();

		assertThat(components.stream().map(ApplicationMetadata.Component::name).toList(), is(MODULES));
		for (var c : components) {
			// Each module's resource names the module, so a shared or misplaced resource shows up here.
			assertThat(c.name(), c.component().RESOURCE_BINARY_NAME, is(c.name()));
		}
	}

	@Test
	void testVersionLevelLayoutMatchesVdyp7() {
		var vdypComponent = new VdypComponent(ApplicationMetadata.resourceName("vdyp-common"));
		var component = new ApplicationMetadata.Component(
				"vdyp-common", vdypComponent, EnumSet.of(MetadataLevel.VERSION)
		);

		var lines = ApplicationMetadata.lines(MetadataLevel.VERSION, 0, List.of(component));

		// Heading indented 3; item indented 6 with the label right aligned in 28 + 3 columns (the longest label plus
		// 3). The version itself
		// comes from the POM, so it is not fixed here.
		assertThat(
				lines,
				contains(
						"   vdyp-common Metadata:",
						"      " + " ".repeat(9) + "Version (Dot Notation): " + vdypComponent.RESOURCE_VERSION_DOT
				)
		);
	}

	@Test
	void testAdditionalIndent() {
		var component = new ApplicationMetadata.Component(
				"vdyp-common", new VdypComponent(ApplicationMetadata.resourceName("vdyp-common")),
				EnumSet.of(MetadataLevel.VERSION)
		);

		var lines = ApplicationMetadata.lines(MetadataLevel.VERSION, 2, List.of(component));

		assertThat(lines.get(0), is("     vdyp-common Metadata:"));
		assertThat(lines.get(1).indexOf("Version (Dot Notation)"), is(2 + 6 + 9));
	}

	@Test
	void testDefaultLevelLogsEveryModuleOnce() {
		var lines = ApplicationMetadata
				.lines(ApplicationMetadata.LEVEL_TO_LOG, 0, ApplicationMetadata.defaultComponents());

		assertThat(lines, hasSize(MODULES.size() * 2));
	}

	@Test
	void testDefaultComponentsAreReadOnce() throws Exception {
		var first = ApplicationMetadata.defaultComponents();

		// Concurrent callers all get the list that was stored first.
		ExecutorService executor = Executors.newFixedThreadPool(8);
		try {
			List<Future<List<ApplicationMetadata.Component>>> futures = new ArrayList<>();
			for (int i = 0; i < 16; i++) {
				futures.add(executor.submit(ApplicationMetadata::defaultComponents));
			}
			for (var f : futures) {
				assertThat(f.get(), sameInstance(first));
			}
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void testNoneLevelLogsNothing() {
		assertThat(ApplicationMetadata.lines(MetadataLevel.NONE, 0, ApplicationMetadata.defaultComponents()), empty());
	}
}
