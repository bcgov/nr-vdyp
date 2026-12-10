package ca.bc.gov.nrs.vdyp.test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import org.opentest4j.AssertionFailedError;

import ca.bc.gov.nrs.vdyp.application.Pass;
import ca.bc.gov.nrs.vdyp.application.Processor;
import ca.bc.gov.nrs.vdyp.common_calculators.BaseAreaTreeDensityDiameter;
import ca.bc.gov.nrs.vdyp.controlmap.ProcessingResolvedControlMap;
import ca.bc.gov.nrs.vdyp.controlmap.ProcessingResolvedControlMapImpl;
import ca.bc.gov.nrs.vdyp.exceptions.ProcessingException;
import ca.bc.gov.nrs.vdyp.io.FileResolver;
import ca.bc.gov.nrs.vdyp.io.parse.common.ResourceParseException;
import ca.bc.gov.nrs.vdyp.io.parse.control.ForwardControlParser;
import ca.bc.gov.nrs.vdyp.io.parse.control.TestProcessingControlParser;
import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.UtilizationVector;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;
import ca.bc.gov.nrs.vdyp.model.VdypSpecies;

public class ProcessingTestUtils {

	public static VdypLayer normalizeLayer(VdypLayer layer) {

		// Set uc All to the sum of the UC values, UC 7.5 and above only, for the summable
		// values, and calculate quad-mean-diameter from these values.

		UtilizationClass ucAll = UtilizationClass.ALL;
		UtilizationClass ucSmall = UtilizationClass.SMALL;

		for (var species : layer.getSpecies().values()) {

			species.getBaseAreaByUtilization().set(
					ucAll, sumUtilizationClassValues(species.getBaseAreaByUtilization(), UtilizationClass.UTIL_CLASSES)
			);
			species.getTreesPerHectareByUtilization().set(
					ucAll,
					sumUtilizationClassValues(species.getTreesPerHectareByUtilization(), UtilizationClass.UTIL_CLASSES)
			);
			species.getWholeStemVolumeByUtilization().set(
					ucAll,
					sumUtilizationClassValues(species.getWholeStemVolumeByUtilization(), UtilizationClass.UTIL_CLASSES)
			);
			species.getCloseUtilizationVolumeByUtilization().set(
					ucAll,
					sumUtilizationClassValues(
							species.getCloseUtilizationVolumeByUtilization(), UtilizationClass.UTIL_CLASSES
					)
			);
			species.getCloseUtilizationVolumeNetOfDecayByUtilization().set(
					ucAll,
					sumUtilizationClassValues(
							species.getCloseUtilizationVolumeNetOfDecayByUtilization(), UtilizationClass.UTIL_CLASSES
					)
			);
			species.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization().set(
					ucAll,
					sumUtilizationClassValues(
							species.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization(),
							UtilizationClass.UTIL_CLASSES
					)
			);

			if (species.getBaseAreaByUtilization().get(ucAll) > 0.0f) {
				species.getQuadraticMeanDiameterByUtilization().set(
						ucAll,
						BaseAreaTreeDensityDiameter.quadMeanDiameter(
								species.getBaseAreaByUtilization().get(ucAll),
								species.getTreesPerHectareByUtilization().get(ucAll)
						)
				);
			}
		}

		// Set the layer's uc All values (for summable types) to the sum of those of the
		// individual species.

		layer.getBaseAreaByUtilization()
				.set(ucAll, sumSpeciesUtilizationClassValues(layer, "BaseArea", UtilizationClass.ALL));
		layer.getTreesPerHectareByUtilization()
				.set(ucAll, sumSpeciesUtilizationClassValues(layer, "TreesPerHectare", UtilizationClass.ALL));
		layer.getWholeStemVolumeByUtilization()
				.set(ucAll, sumSpeciesUtilizationClassValues(layer, "WholeStemVolume", UtilizationClass.ALL));
		layer.getCloseUtilizationVolumeByUtilization()
				.set(ucAll, sumSpeciesUtilizationClassValues(layer, "CloseUtilizationVolume", UtilizationClass.ALL));
		layer.getCloseUtilizationVolumeNetOfDecayByUtilization().set(
				ucAll, sumSpeciesUtilizationClassValues(layer, "CloseUtilizationVolumeNetOfDecay", UtilizationClass.ALL)
		);
		layer.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization().set(
				ucAll,
				sumSpeciesUtilizationClassValues(
						layer, "CloseUtilizationVolumeNetOfDecayAndWaste", UtilizationClass.ALL
				)
		);

		// Calculate the layer's uc All values for quad-mean-diameter and lorey height

		float sumLoreyHeightByBasalAreaSmall = 0.0f;
		float sumBasalAreaSmall = 0.0f;
		float sumLoreyHeightByBasalAreaAll = 0.0f;

		for (var species : layer.getSpecies().values()) {
			sumLoreyHeightByBasalAreaSmall += species.getLoreyHeightByUtilization().get(ucSmall)
					* species.getBaseAreaByUtilization().get(ucSmall);
			sumBasalAreaSmall += species.getBaseAreaByUtilization().get(ucSmall);
			sumLoreyHeightByBasalAreaAll += species.getLoreyHeightByUtilization().get(ucAll)
					* species.getBaseAreaByUtilization().get(ucAll);
		}

		if (layer.getBaseAreaByUtilization().get(ucAll) > 0.0f) {
			layer.getQuadraticMeanDiameterByUtilization().set(
					ucAll,
					BaseAreaTreeDensityDiameter.quadMeanDiameter(
							layer.getBaseAreaByUtilization().get(ucAll),
							layer.getTreesPerHectareByUtilization().get(ucAll)
					)
			);
			layer.getLoreyHeightByUtilization()
					.set(ucAll, sumLoreyHeightByBasalAreaAll / layer.getBaseAreaByUtilization().get(ucAll));
		}

		// Calculate the layer's lorey height uc Small value

		if (sumBasalAreaSmall > 0.0f) {
			layer.getLoreyHeightByUtilization().set(ucSmall, sumLoreyHeightByBasalAreaSmall / sumBasalAreaSmall);
		}

		// Finally, set the layer's summable UC values (other than All, which was computed above) to
		// the sums of those of each of the species.

		for (UtilizationClass uc : UtilizationClass.ALL_CLASSES) {
			layer.getBaseAreaByUtilization().set(uc, sumSpeciesUtilizationClassValues(layer, "BaseArea", uc));
			layer.getTreesPerHectareByUtilization()
					.set(uc, sumSpeciesUtilizationClassValues(layer, "TreesPerHectare", uc));
			layer.getWholeStemVolumeByUtilization()
					.set(uc, sumSpeciesUtilizationClassValues(layer, "WholeStemVolume", uc));
			layer.getCloseUtilizationVolumeByUtilization()
					.set(uc, sumSpeciesUtilizationClassValues(layer, "CloseUtilizationVolume", uc));
			layer.getCloseUtilizationVolumeNetOfDecayByUtilization()
					.set(uc, sumSpeciesUtilizationClassValues(layer, "CloseUtilizationVolumeNetOfDecay", uc));
			layer.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization()
					.set(uc, sumSpeciesUtilizationClassValues(layer, "CloseUtilizationVolumeNetOfDecayAndWaste", uc));
		}

		return layer;
	}

	public static float sumUtilizationClassValues(UtilizationVector ucValues, List<UtilizationClass> subjects) {
		float sum = 0.0f;

		for (UtilizationClass uc : UtilizationClass.values()) {
			if (subjects.contains(uc)) {
				sum += ucValues.get(uc);
			}
		}

		return sum;
	}

	public static float sumSpeciesUtilizationClassValues(VdypLayer layer, String uvName, UtilizationClass uc) {
		float sum = 0.0f;

		for (VdypSpecies species : layer.getSpecies().values()) {
			switch (uvName) {
			case "CloseUtilizationVolumeNetOfDecayWasteAndBreakage":
				sum += species.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization().get(uc);
				break;
			case "CloseUtilizationVolumeNetOfDecayAndWaste":
				sum += species.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization().get(uc);
				break;
			case "CloseUtilizationVolumeNetOfDecay":
				sum += species.getCloseUtilizationVolumeNetOfDecayByUtilization().get(uc);
				break;
			case "CloseUtilizationVolume":
				sum += species.getCloseUtilizationVolumeByUtilization().get(uc);
				break;
			case "WholeStemVolume":
				sum += species.getWholeStemVolumeByUtilization().get(uc);
				break;
			case "TreesPerHectare":
				sum += species.getTreesPerHectareByUtilization().get(uc);
				break;
			case "BaseArea":
				sum += species.getBaseAreaByUtilization().get(uc);
				break;
			default:
				throw new IllegalStateException(uvName + " is not a known utilization vector name");
			}
		}

		return sum;
	}

	/**
	 * Load the control map from resources in the test package using the full control map parser.
	 */
	public static Map<String, Object> loadControlMap() {
		return loadControlMap("VDYP.CTR");
	}

	/**
	 * Load the control map from resources in the test package using the full control map parser.
	 */
	public static Map<String, Object> loadBackControlMap() {
		return loadControlMap("VDYPBACK.CTR");
	}

	/**
	 * Load the control map from resources in the test package using the full control map parser.
	 */
	public static Map<String, Object> loadControlMap(String fileName) {
		var parser = new TestProcessingControlParser();
		try {
			return TestUtils.loadControlMap(parser, TestUtils.class, fileName);
		} catch (IOException | ResourceParseException ex) {
			throw new AssertionFailedError(null, ex);
		}
	}

	/**
	 * Load the specified control map and run the given processor with it.
	 *
	 * @param fp             Processor to run
	 * @param outputResolver Resolver for the output path
	 * @param controlPath    Name of a control map. Should be a resource on the classpath for TestUtils.
	 * @param vdypPassSet    Pass set to configure the run.
	 * @throws ProcessingException
	 */
	public static void runForwardProcessor(
			Processor<?> fp, FileResolver outputResolver, final String controlPath, EnumSet<Pass> vdypPassSet
	) throws ProcessingException {
		runForwardProcessor(fp, outputResolver, controlPath, vdypPassSet, cm -> {
		});
	}

	/**
	 * Load the specified control map and modify it the run the given processor with it.
	 *
	 * @param fp               Processor to run
	 * @param outputResolver   Resolver for the output path
	 * @param controlPath      Name of a control map. Should be a resource on the classpath for TestUtils.
	 * @param vdypPassSet      Pass set to configure the run.
	 * @param mutateControlMap Mutate the control map before running the processor.
	 * @throws ProcessingException
	 */
	public static void runForwardProcessor(
			Processor<?> fp, FileResolver outputResolver, final String controlPath, EnumSet<Pass> vdypPassSet,
			Consumer<ProcessingResolvedControlMap> mutateControlMap
	) throws ProcessingException {
		var rawControlMap = TestUtils.loadControlMap(new ForwardControlParser(), Path.of(controlPath));
		var controlMap = new ProcessingResolvedControlMapImpl(rawControlMap);
		mutateControlMap.accept(controlMap);
		fp.process(vdypPassSet, controlMap, Optional.of(outputResolver), p -> true);
	}

}
