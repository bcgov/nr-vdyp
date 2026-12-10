package ca.bc.gov.nrs.vdyp.ecore.projection;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import ca.bc.gov.nrs.vdyp.application.BinaryMetadataItem;
import ca.bc.gov.nrs.vdyp.application.MetadataLevel;
import ca.bc.gov.nrs.vdyp.application.VdypComponent;

/**
 * The compile time metadata of the modules that take part in a projection. Port of 'binariesToLog' and
 * 'Console_LogMetadata' in VDYP7 console_metadata.c.
 */
public final class ApplicationMetadata {

	/**
	 * The amount of metadata logged at the start of each projection. VDYP7Console reads this from its '-metadata'
	 * option; the default there, and the fixed value here, is 'Version'.
	 */
	public static final MetadataLevel LEVEL_TO_LOG = MetadataLevel.VERSION;

	/**
	 * One entry of the VDYP7 'binariesToLog' table.
	 *
	 * @param name      the name shown in the "&lt;name&gt; Metadata:" heading
	 * @param component the metadata of the module
	 * @param loggedAt  the levels at which the module is logged (the 'doDump' column)
	 */
	public record Component(String name, VdypComponent component, Set<MetadataLevel> loggedAt) {
	}

	private static final Set<MetadataLevel> VERSION_AND_ABOVE = EnumSet
			.of(MetadataLevel.VERSION, MetadataLevel.MIN_IDENT, MetadataLevel.MAIN, MetadataLevel.ALL);

	/**
	 * The components, read on first use. If two threads read them at the same time, the first list stored is kept and
	 * returned to both. If reading fails, nothing is stored and the next call tries again.
	 */
	private static final AtomicReference<List<Component>> defaultComponents = new AtomicReference<>();

	private ApplicationMetadata() {
	}

	/**
	 * The Java equivalent of the VDYP7 'binariesToLog' table, in the VDYP7 order. Each Java module takes the flags of
	 * the VDYP7 binary it replaces:
	 * <ul>
	 * <li>vdyp-extended-core: VDYP7Console, VDYP7Interface and VDYP7Core</li>
	 * <li>vdyp-common: VDYP7Support</li>
	 * <li>vdyp-back: V7 BACK</li>
	 * <li>vdyp-fip: V7 FIP</li>
	 * <li>vdyp-forward: V7 VDYP</li>
	 * <li>vdyp-vri: V7 VRI</li>
	 * <li>vdyp-si32 and vdyp-sindex: VDYP7SI</li>
	 * </ul>
	 * The VDYP7 binaries V7 ADJST, V7 IO, VDYP7IO, Processing Msgs, CSV Record Set, Dynamic Logging, OS Env Support,
	 * V7Generics and Common Library have no Java module of their own and are not listed.
	 *
	 * @return the components, read from each module's META-INF/vdyp/&lt;module&gt;/component.properties resource
	 * @throws IllegalStateException if a module's metadata resource cannot be read
	 */
	public static List<Component> defaultComponents() {
		List<Component> result = defaultComponents.get();
		if (result == null) {
			result = List.of(
					component("vdyp-extended-core", VERSION_AND_ABOVE), //
					component("vdyp-common", VERSION_AND_ABOVE), //
					component("vdyp-back", VERSION_AND_ABOVE), //
					component("vdyp-fip", VERSION_AND_ABOVE), //
					component("vdyp-forward", VERSION_AND_ABOVE), //
					component("vdyp-vri", VERSION_AND_ABOVE), //
					component("vdyp-si32", VERSION_AND_ABOVE), //
					component("vdyp-sindex", VERSION_AND_ABOVE)
			);
			if (!defaultComponents.compareAndSet(null, result)) {
				result = defaultComponents.get();
			}
		}
		return result;
	}

	/**
	 * @param moduleName the module (artifact) name
	 * @return the name of the class path resource that holds the module's metadata
	 */
	public static String resourceName(String moduleName) {
		return VdypComponent.moduleResourceName(moduleName);
	}

	private static Component component(String moduleName, Set<MetadataLevel> loggedAt) {
		return new Component(moduleName, new VdypComponent(resourceName(moduleName)), loggedAt);
	}

	/**
	 * Build the lines that VDYP7 'Console_LogMetadata' logs, using the layout of 'DynLog_DumpMetadata' with the
	 * non-human-readable labels: a heading indented 3 spaces for each component logged at the level, then one line per
	 * item logged at the level, indented 6 spaces, with the label right aligned to the longest label plus 3.
	 *
	 * @param level        the amount of metadata to include
	 * @param addtnlIndent additional indent, in spaces, applied to every line
	 * @param components   the components to report on
	 * @return the lines to log, in order
	 */
	public static List<String> lines(MetadataLevel level, int addtnlIndent, List<Component> components) {
		List<String> lines = new ArrayList<>();
		int fieldWidth = BinaryMetadataItem.maxLabelLength(false) + 3;
		String headingIndent = " ".repeat(addtnlIndent + 3);
		String itemIndent = " ".repeat(addtnlIndent + 6);

		for (Component c : components) {
			if (c.loggedAt().contains(level)) {
				lines.add(headingIndent + c.name() + " Metadata:");
				for (BinaryMetadataItem item : BinaryMetadataItem.values()) {
					if (item.isLoggedAt(level)) {
						lines.add(
								itemIndent + String.format(
										"%" + fieldWidth + "s: %s", item.getLabel(false), item.getValue(c.component())
								)
						);
					}
				}
			}
		}
		return lines;
	}
}
