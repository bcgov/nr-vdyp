package ca.bc.gov.nrs.vdyp.io.write;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Deque;
import java.util.LinkedList;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import ca.bc.gov.nrs.vdyp.common.ControlKey;
import ca.bc.gov.nrs.vdyp.common.FixedWidthFormat;
import ca.bc.gov.nrs.vdyp.common.FloatUnaryOperator;
import ca.bc.gov.nrs.vdyp.common.Utils;
import ca.bc.gov.nrs.vdyp.common_calculators.BaseAreaTreeDensityDiameter;
import ca.bc.gov.nrs.vdyp.controlmap.CachingResolvedControlMapImpl;
import ca.bc.gov.nrs.vdyp.controlmap.ResolvedControlMap;
import ca.bc.gov.nrs.vdyp.io.FileResolver;
import ca.bc.gov.nrs.vdyp.math.FloatMath;
import ca.bc.gov.nrs.vdyp.model.BecDefinition;
import ca.bc.gov.nrs.vdyp.model.LayerType;
import ca.bc.gov.nrs.vdyp.model.PolygonIdentifier;
import ca.bc.gov.nrs.vdyp.model.PolygonMode;
import ca.bc.gov.nrs.vdyp.model.Sp64Distribution;
import ca.bc.gov.nrs.vdyp.model.UtilizationClass;
import ca.bc.gov.nrs.vdyp.model.UtilizationVector;
import ca.bc.gov.nrs.vdyp.model.VdypLayer;
import ca.bc.gov.nrs.vdyp.model.VdypPolygon;
import ca.bc.gov.nrs.vdyp.model.VdypSite;
import ca.bc.gov.nrs.vdyp.model.VdypSpecies;
import ca.bc.gov.nrs.vdyp.model.VdypUtilizationHolder;

/**
 * Write files to be input into VRI Adjust.
 */
public class VdypOutputWriter implements Closeable {

	protected final OutputStream polygonFile;
	protected final OutputStream speciesFile;
	protected final OutputStream utilizationFile;
	protected Optional<OutputStream> compatibilityVariablesFile;

	private ResolvedControlMap controlMap;

	static final String POLY_IDENTIFIER_FORMAT = "%-25s";
	static final String LAYER_TYPE_FORMAT = "%-1s";
	static final String SPEC_IDENTIFIER_FORMAT = "%-2s";
	static final String SPEC_INDEX_FORMAT = "%2d";
	static final String SPEC_DIST_FORMAT = "%-3s%5.1f";
	static final String DISTANCE_FORMAT = "%6.2f";
	static final String AGE_FORMAT = "%6.1f";

	static final float EMPTY_FLOAT = -9f;
	static final int EMPTY_INT = -9;

	// FORMAT(A25, 1x, A4, 1x, A1, I6, I3, I3, I3 )
	static final String POLY_FORMAT = POLY_IDENTIFIER_FORMAT + " %-4s %1s%6d%3d%3d%3d\n";

	// FORMAT(A25, 1x, A1, 1x, I2, 1x, A2, 1x, A32, 2f6.2, 3f6.1, I2, I3)
	static final String SPEC_FORMAT = POLY_IDENTIFIER_FORMAT + " " + LAYER_TYPE_FORMAT + " " + SPEC_INDEX_FORMAT + " "
			+ SPEC_IDENTIFIER_FORMAT + " " + SPEC_DIST_FORMAT.repeat(4) + DISTANCE_FORMAT.repeat(2)
			+ AGE_FORMAT.repeat(3) + "%2d%3d\n";

	// 082E004 615 1988 P 0 0 19.97867 1485.82 13.0660 117.9938 67.7539 67.0665
	// 66.8413 65.4214 13.1
	// FORMAT (A25, 1x, A1, 1x, I2, 1x, A2, I3, F9.5, F9.2, F9.4, 5F9.4, F6.1)
	static final String UTIL_FORMAT = POLY_IDENTIFIER_FORMAT + " " + LAYER_TYPE_FORMAT + " " + SPEC_INDEX_FORMAT + " "
			+ SPEC_IDENTIFIER_FORMAT + "%3d%9.5f%9.2f%9.4f%9.4f%9.4f%9.4f%9.4f%9.4f%6.1f\n";

	static final String END_RECORD_FORMAT = POLY_IDENTIFIER_FORMAT + "  \n";

	// The formats are parsed once; String.format parses them again for every record written.
	private static final FixedWidthFormat POLY_RECORD = FixedWidthFormat.compile(POLY_FORMAT);
	private static final FixedWidthFormat SPEC_RECORD = FixedWidthFormat.compile(SPEC_FORMAT);
	private static final FixedWidthFormat UTIL_RECORD = FixedWidthFormat.compile(UTIL_FORMAT);
	private static final FixedWidthFormat END_RECORD = FixedWidthFormat.compile(END_RECORD_FORMAT);

	/** See {@link #setWriteSiteForPrimarySpeciesOnly(boolean)}. */
	private boolean writeSiteForPrimarySpeciesOnly = false;

	/** Reused for each record; a writer is used by one thread at a time. */
	private final StringBuilder recordBuffer = new StringBuilder(256);

	/**
	 * Create a writer for Vdyp output files using the provided OutputStreams and an empty Optional for the
	 * compatibility variables file. The controlMap provided is used by the implementation when needed.
	 * <p>
	 * The Streams will be closed when the writer is closed.
	 *
	 * @param controlMap
	 * @param polygonFile
	 * @param speciesFile
	 * @param utilizationFile
	 */
	public VdypOutputWriter(
			Map<String, Object> controlMap, OutputStream polygonFile, OutputStream speciesFile,
			OutputStream utilizationFile
	) {
		this(controlMap, polygonFile, speciesFile, utilizationFile, Optional.empty());
	}

	/**
	 * Create a writer for Vdyp output files using provided OutputStreams. The controlMap provided is used by the
	 * implementation when needed.
	 * <p>
	 * The Streams will be closed when the writer is closed.
	 *
	 * @param controlMap
	 * @param polygonFile
	 * @param speciesFile
	 * @param utilizationFile
	 * @param compatibilityVariablesFile
	 */
	public VdypOutputWriter(
			Map<String, Object> controlMap, OutputStream polygonFile, OutputStream speciesFile,
			OutputStream utilizationFile, Optional<OutputStream> compatibilityVariablesFile
	) {
		this.controlMap = new CachingResolvedControlMapImpl(controlMap);
		this.polygonFile = polygonFile;
		this.speciesFile = speciesFile;
		this.utilizationFile = utilizationFile;
		this.compatibilityVariablesFile = compatibilityVariablesFile;
	}

	/**
	 * Create a writer for Vdyp output files. The output streams are created from values in the given control map
	 * resolved against the given resolver.
	 *
	 * @param controlMap
	 * @param resolver
	 */
	public VdypOutputWriter(Map<String, Object> controlMap, FileResolver resolver) throws IOException {
		this(
				controlMap, //
				getOutputStream(controlMap, resolver, ControlKey.VDYP_OUTPUT_VDYP_POLYGON.name()), //
				getOutputStream(controlMap, resolver, ControlKey.VDYP_OUTPUT_VDYP_LAYER_BY_SPECIES.name()), //
				getOutputStream(controlMap, resolver, ControlKey.VDYP_OUTPUT_VDYP_LAYER_BY_SP0_BY_UTIL.name()), //
				controlMap.containsKey(ControlKey.VDYP_OUTPUT_COMPATIBILITY_VARIABLES.name()) //
						? Optional.of(
								getOutputStream(
										controlMap, resolver, ControlKey.VDYP_OUTPUT_COMPATIBILITY_VARIABLES.name()
								)
						) //
						: Optional.empty() //
		);
	}

	/**
	 * Create a writer for Vdyp output files. The output streams are created from values in the given control map
	 * already assumed to have been resolved (i.e., be absolute path names).
	 *
	 * @param controlMap
	 */
	public VdypOutputWriter(Map<String, Object> controlMap) throws IOException {
		this(
				controlMap, //
				getOutputStream(controlMap, ControlKey.VDYP_OUTPUT_VDYP_POLYGON.name()), //
				getOutputStream(controlMap, ControlKey.VDYP_OUTPUT_VDYP_LAYER_BY_SPECIES.name()), //
				getOutputStream(controlMap, ControlKey.VDYP_OUTPUT_VDYP_LAYER_BY_SP0_BY_UTIL.name()), //
				controlMap.containsKey(ControlKey.VDYP_OUTPUT_COMPATIBILITY_VARIABLES.name())
						? Optional
								.of(getOutputStream(controlMap, ControlKey.VDYP_OUTPUT_COMPATIBILITY_VARIABLES.name()))
						: Optional.empty()
		);
	}

	/**
	 * Write the given polygon record for the given year to the polygon file.
	 *
	 * @param polygon the polygon to be written
	 * @param year    the year of the polygon
	 * @throws IOException
	 */
	public void writePolygonWithSpeciesAndUtilizationForYear(VdypPolygon polygon, int year) throws IOException {
		writePolygonWithSpeciesAndUtilization(
				polygon, new PolygonIdentifier(polygon.getPolygonIdentifier().getBase(), year)
		);
	}

	/**
	 * Output a polygon and its children.
	 *
	 * @param polygon
	 * @throws IOException
	 */
	// VDYP_OUT when JPROGRAM = 1 (FIPSTART) or 3 (VRISTART)
	public void writePolygonWithSpeciesAndUtilization(VdypPolygon polygon) throws IOException {
		writePolygonWithSpeciesAndUtilization(polygon, polygon.getPolygonIdentifier());
	}

	void writePolygonWithSpeciesAndUtilization(VdypPolygon polygon, PolygonIdentifier polyIdOverride)
			throws IOException {

		writePolygon(polygon, polyIdOverride);

		// Primary then Veteran (if present)
		var sortedLayers = polygon.getLayers().values().stream()
				.sorted((l1, l2) -> l1.getLayerType().getIndex() - l2.getLayerType().getIndex()).toList();

		// The original VDYP7 system performs this task at this location, storing the result in
		// a separate COMMON. Here, we store the result in the Polygon, knowing that the originally
		// calculated values are not being used.
		sortedLayers.stream().forEach(
				l -> calculateCuVolumeLessDecayWastageBreakage(controlMap, l, polygon.getBiogeoclimaticZone())
		);

		for (var layer : sortedLayers) {
			writeUtilization(polygon, layer, layer, polyIdOverride);
			for (var species : layer.getOrderedSpecies()) {
				writeSpecies(layer, species, polyIdOverride);
				writeUtilization(polygon, layer, species, polyIdOverride);
			}
		}
		writeSpeciesEndRecord(polygon, polyIdOverride);
		writeUtilizationEndRecord(polygon, polyIdOverride);
	}

	static void calculateCuVolumeLessDecayWastageBreakage(
			ResolvedControlMap controlMap, VdypLayer layer, BecDefinition bec
	) {

		// Technically, BreakageEquationGroups are not required. If missing, it will not be
		// possible for this method to do its work; but, it's still not an error.
		try {
			var beg = controlMap.getBreakageEquationGroups();

			for (VdypSpecies s : layer.getSpecies().values()) {

				String sp0 = s.getGenus();
				int breakageEquationGroup = beg.get(sp0, bec.getAlias());

				var breakageCoefficients = controlMap.getNetBreakageMap().get(breakageEquationGroup);
				var a1 = breakageCoefficients.getCoe(1);
				var a2 = breakageCoefficients.getCoe(2);
				var a3 = breakageCoefficients.getCoe(3);
				var a4 = breakageCoefficients.getCoe(4);

				var speciesCuVolumeLessDWBByUtilization = s
						.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization();

				var speciesCuVolumeLessDWBSum = 0.0f;
				for (UtilizationClass uc : UtilizationClass.UTIL_CLASSES) {
					var ba = s.getBaseAreaByUtilization().get(uc);
					var tph = s.getTreesPerHectareByUtilization().get(uc);
					var dq = (ba > 0) ? BaseAreaTreeDensityDiameter.quadMeanDiameter(ba, tph) : 0.0f;
					var cuVolume = s.getCloseUtilizationVolumeByUtilization().get(uc);
					var cuVolumeLessDW = s.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization().get(uc);

					var breakagePercent = FloatMath.clamp(a1 + a2 * FloatMath.log(dq), a3, a4);
					var breakage = Math.min(breakagePercent / 100.0f * cuVolume, cuVolumeLessDW);
					if (cuVolumeLessDW <= 0.0f) {
						speciesCuVolumeLessDWBByUtilization.set(uc, 0.0f);
					} else {
						var cuVolumeLessDWBforUc = cuVolumeLessDW - breakage;
						speciesCuVolumeLessDWBByUtilization.set(uc, cuVolumeLessDWBforUc);
						speciesCuVolumeLessDWBSum += cuVolumeLessDWBforUc;
					}
				}

				speciesCuVolumeLessDWBByUtilization.set(UtilizationClass.SMALL, 0.0f);
				speciesCuVolumeLessDWBByUtilization.set(UtilizationClass.ALL, speciesCuVolumeLessDWBSum);
			}

			var layerCuVolumeLessDWBByUtilization = layer
					.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization();
			for (UtilizationClass uc : UtilizationClass.values()) {
				var layerCuVolumeLessDWBSum = 0.0f;
				for (VdypSpecies s : layer.getSpecies().values()) {
					var speciesCuVolumeLessDWBByUtilization = s
							.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization();
					layerCuVolumeLessDWBSum += speciesCuVolumeLessDWBByUtilization.get(uc);
				}
				layerCuVolumeLessDWBByUtilization.set(uc, layerCuVolumeLessDWBSum);
			}
		} catch (NoSuchElementException e) {
			// continue
		}
	}

	private static OutputStream getOutputStream(Map<String, Object> controlMap, FileResolver resolver, String key)
			throws IOException {
		String fileName = Utils.expectParsedControl(controlMap, key, String.class);
		// Buffer the stream: records are written one formatted line at a time, which is otherwise one system call
		// per line.
		return new BufferedOutputStream(resolver.resolveForOutput(fileName));
	}

	private static OutputStream getOutputStream(Map<String, Object> controlMap, String key) throws IOException {
		var outputFilePath = Utils.expectParsedControl(controlMap, key, Path.class);
		return new BufferedOutputStream(Files.newOutputStream(outputFilePath));
	}

	/**
	 * V7W_AIP - Write the given polygon record to the polygon file
	 *
	 * @param polygon
	 * @param polyIdOverride
	 * @throws IOException
	 */
	void writePolygon(VdypPolygon polygon, PolygonIdentifier polyIdOverride) throws IOException {

		writeFormat(
				polygonFile, //
				POLY_RECORD, //

				polyIdOverride, //
				polygon.getBiogeoclimaticZone().getAlias(), //
				polygon.getForestInventoryZone(), //

				polygon.getPercentAvailable().intValue(), //
				polygon.requirePrimaryLayer().getInventoryTypeGroup().orElse(EMPTY_INT), //
				polygon.requirePrimaryLayer().getEmpiricalRelationshipParameterIndex().orElse(EMPTY_INT), //
				polygon.getMode().orElse(PolygonMode.START).getCode()
		);
	}

	/**
	 * Write a species record to the species file
	 *
	 * @param layer
	 * @param spec
	 * @param polyIdOverride
	 * @throws IOException
	 */
	void writeSpecies(VdypLayer layer, VdypSpecies spec, PolygonIdentifier polyIdOverride) throws IOException {

		// Ensure we have a list of 4 distribution entries
		var specDistributionEntries = Stream.concat(
				spec.getSp64DistributionSet().getSp64DistributionList().stream(),
				Stream.generate(() -> new Sp64Distribution(0, "", 0f))
		).limit(4).toList();
		boolean isPrimary = layer.getPrimaryGenus().map(spec.getGenus()::equals).orElse(false);
		// 082E004 615 1988 P 9 L LW 100.0 0.0 0.0 0.0 -9.00 -9.00 -9.0 -9.0 -9.0 0 -9
		writeFormat(
				speciesFile, //
				SPEC_RECORD, //

				polyIdOverride, //
				spec.getLayerType().getAlias(), //

				spec.getGenusIndex(), //
				spec.getGenus(), //

				specDistributionEntries.get(0).getGenusAlias(), //
				specDistributionEntries.get(0).getPercentage(), //
				specDistributionEntries.get(1).getGenusAlias(), //
				specDistributionEntries.get(1).getPercentage(), //
				specDistributionEntries.get(2).getGenusAlias(), //
				specDistributionEntries.get(2).getPercentage(), //
				specDistributionEntries.get(3).getGenusAlias(), //
				specDistributionEntries.get(3).getPercentage(), //

				siteValue(isPrimary, VdypSite::getSiteIndex, spec), //
				siteValue(isPrimary, VdypSite::getHeight, spec), //
				siteValue(isPrimary, VdypSite::getAgeTotal, spec), //
				siteValue(isPrimary, VdypSite::getYearsAtBreastHeight, spec), //
				siteValue(isPrimary, VdypSite::getYearsToBreastHeight, spec), //
				isPrimary ? 1 : 0, //
				spec.getSite().flatMap(VdypSite::getSiteCurveNumber).orElse(EMPTY_INT) //
		);

	}

	private float siteValue(boolean isPrimary, Function<VdypSite, Optional<Float>> getter, VdypSpecies spec) {
		if (writeSiteForPrimarySpeciesOnly && !isPrimary) {
			return EMPTY_FLOAT;
		}
		return spec.getSite().flatMap(getter).filter(Float::isFinite).orElse(EMPTY_FLOAT);
	}

	/**
	 * VOUTLS1: when writing VDYPBACK output (JPROGRAM 7), VDYP7 writes the site index, dominant height, total age,
	 * breast height age and years to breast height of the primary species only, and -9 for those of every other
	 * species, whose site values BACK does not regress.
	 *
	 * @param writeSiteForPrimarySpeciesOnly <code>true</code> to write empty site values for non-primary species
	 */
	public void setWriteSiteForPrimarySpeciesOnly(boolean writeSiteForPrimarySpeciesOnly) {
		this.writeSiteForPrimarySpeciesOnly = writeSiteForPrimarySpeciesOnly;
	}

	/**
	 * Returns a multiplier that will be applied to base area, tree density, and volume values when writing.
	 *
	 * @param polygon
	 * @param layer
	 * @return if layer is PRIMARY, the polygon's precentage available or else (VETERAN) return 1.0.
	 */
	protected float fractionForest(VdypPolygon polygon, VdypLayer layer) {
		return LayerType.PRIMARY.equals(layer.getLayerType()) ? polygon.getPercentAvailable() / 100f : 1.0f;
	}

	/**
	 * Multiply two values if the first is positive, otherwise return the first without modification.
	 *
	 * @param value
	 * @param factor
	 * @return
	 */
	float safeMultiply(float value, float factor) {
		if (value <= 0) {
			return value;
		}

		return value * factor;
	}

	static float utilValue(UtilizationVector vector, float fractionForest, UtilizationClass uc) {
		return utilValue(vector, value -> value * fractionForest, uc);
	}

	static float utilValue(UtilizationVector vector, FloatUnaryOperator modify, UtilizationClass uc) {
		float value = vector.get(uc);
		if (Float.isNaN(value)) {
			return EMPTY_FLOAT;
		}
		return modify.applyAsFloat(value);
	}

	/**
	 * Write the utilization records for a layer or species to the utilization file.
	 *
	 * @param layer
	 * @param utils
	 * @param polyIdOverride
	 * @throws IOException
	 */
	// V7W_AIU Internalized loop over utilization classes
	void writeUtilization(
			VdypPolygon polygon, VdypLayer layer, VdypUtilizationHolder utils, PolygonIdentifier polyIdOverride
	) throws IOException {
		Optional<String> specId = Optional.empty();
		Optional<Integer> specIndex = Optional.empty();
		if (utils instanceof VdypSpecies spec) {
			specId = Optional.of(spec.getGenus());
			specIndex = Optional.of(spec.getGenusIndex());
		}

		float fractionForest = fractionForest(polygon, layer);

		for (var uc : UtilizationClass.values()) {
			Optional<Float> height = Optional.empty();
			if (uc.index < 1) {
				height = Optional.of(utils.getLoreyHeightByUtilization().getCoe(uc.index)).filter(x -> x > 0f);
			}
			Optional<Float> quadMeanDiameter = Optional.empty();
			if (utils.getBaseAreaByUtilization().getCoe(uc.index) > 0) {
				quadMeanDiameter = Optional.of(
						BaseAreaTreeDensityDiameter.quadMeanDiameter(
								utils.getBaseAreaByUtilization().getCoe(uc.index),
								utils.getTreesPerHectareByUtilization().getCoe(uc.index)
						)
				);
			}

			writeFormat(
					utilizationFile, //
					UTIL_RECORD, //

					polyIdOverride, //
					layer.getLayerType().getAlias(), //

					specIndex.orElse(0), //
					specId.orElse("  "), //

					uc.index, utilValue(utils.getBaseAreaByUtilization(), fractionForest, uc), //
					utilValue(utils.getTreesPerHectareByUtilization(), fractionForest, uc), //
					height.orElse(EMPTY_FLOAT), //

					utilValue(utils.getWholeStemVolumeByUtilization(), fractionForest, uc), //
					utilValue(utils.getCloseUtilizationVolumeByUtilization(), fractionForest, uc), //
					utilValue(utils.getCloseUtilizationVolumeNetOfDecayByUtilization(), fractionForest, uc), //
					utilValue(utils.getCloseUtilizationVolumeNetOfDecayAndWasteByUtilization(), fractionForest, uc), //
					utilValue(
							utils.getCloseUtilizationVolumeNetOfDecayWasteAndBreakageByUtilization(),
							value -> safeMultiply(value, fractionForest), uc
					), //

					quadMeanDiameter.orElse(layer.getLayerType() == LayerType.PRIMARY ? //
							EMPTY_FLOAT : 0f
					) // FIXME: VDYP7 is being inconsistent. Should consider using -9 for both.
			);
		}
	}

	private void writeEndRecord(OutputStream os, VdypPolygon polygon, PolygonIdentifier polyIdOverride)
			throws IOException {
		writeFormat(os, END_RECORD, polyIdOverride);
	}

	private void writeUtilizationEndRecord(VdypPolygon polygon, PolygonIdentifier polyIdOverride) throws IOException {
		writeEndRecord(utilizationFile, polygon, polyIdOverride);
	}

	private void writeSpeciesEndRecord(VdypPolygon polygon, PolygonIdentifier polyIdOverride) throws IOException {
		writeEndRecord(speciesFile, polygon, polyIdOverride);
	}

	void writeFormat(OutputStream os, FixedWidthFormat format, Object... params) throws IOException {
		recordBuffer.setLength(0);
		format.formatTo(recordBuffer, params);
		os.write(recordBuffer.toString().getBytes());
	}

	@Override
	public void close() throws IOException {
		Deque<IOException> exceptions = new LinkedList<>();
		Utils.close(exceptions, polygonFile, Optional.empty(), "polygon file");
		Utils.close(exceptions, speciesFile, Optional.empty(), "species file");
		Utils.close(exceptions, utilizationFile, Optional.empty(), "utilization file");
		Utils.close(exceptions, compatibilityVariablesFile, Optional.empty(), "compatibility variables file");
		Utils.throwIfPresent(Utils.aggregateExceptionsAsSupressed(exceptions));
	}
}
