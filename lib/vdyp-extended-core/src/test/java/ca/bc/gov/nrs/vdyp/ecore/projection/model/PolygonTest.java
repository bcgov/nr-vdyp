package ca.bc.gov.nrs.vdyp.ecore.projection.model;

import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.notPresent;
import static ca.bc.gov.nrs.vdyp.test.VdypMatchers.present;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.iterableWithSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.AbstractProjectionRequestException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonValidationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.PolygonMessageKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.HcsvPolygonRecordBean;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.CfsEcoZoneCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.InventoryStandard;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.LayerSummarizationModeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.NonVegetationTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.OtherVegetationTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ReturnCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.SilviculturalBaseCode;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;

public class PolygonTest {
	@ParameterizedTest
	@EnumSource(value = PolygonMessageKind.class, names = { "NO_PROJECTED_DATA", "NO_PROJECTED_DATA_NO_YEAR" })
	void testCheckedMessagesCompareConfiguredArguments(PolygonMessageKind kind) {
		var polygon = new Polygon.Builder().featureId(1).build();
		for (String subject : List.of("the layer", "species PL", "species S")) {
			polygon.addCheckedMessage(
					builder -> builder.details(
							ReturnCode.ERROR_SPECIESNOTFOUND, MessageSeverityCode.INFORMATION, kind, subject, 180, 2013
					)
			);
			// A later age/year for the same subject is still a duplicate.
			polygon.addCheckedMessage(
					builder -> builder.details(
							ReturnCode.ERROR_SPECIESNOTFOUND, MessageSeverityCode.INFORMATION, kind,
							new String(subject), 181, 2014
					)
			);
		}
		assertThat(polygon.getMessages().size(), is(3));
	}

	@Test
	void testCheckedMessagesAreAppropriatelyAdded() {
		var polygon = new Polygon.Builder().featureId(1).build();
		// Species too short can by added once for each species
		for (var kind : List.of(PolygonMessageKind.SPECIES_TOO_SHORT, PolygonMessageKind.LOW_SITE)) {
			polygon.addCheckedMessage(
					builder -> builder.details(
							ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.INFORMATION, kind, 10, 180, "PL"
					)
			);
			var duplicate = new PolygonMessage.Builder().polygon(polygon)
					.details(ReturnCode.ERROR_INVALIDSITEINFO, MessageSeverityCode.INFORMATION, kind, 20, 181, "S")
					.build();
			polygon.addCheckedMessage(duplicate);
		}
		assertThat(polygon.getMessages().size(), is(3));
	}

	@Test
	void testTargetedVriVeteranWithoutSpeciesIsRejected() {
		var polygon = new Polygon.Builder().featureId(1).inventoryStandard(InventoryStandard.VRI).build();
		var primary = new Layer.Builder().layerId("2").polygon(polygon).crownClosure((short) 40).build();
		var veteran = new Layer.Builder().layerId("1").polygon(polygon).crownClosure((short) 4).build();
		polygon.getLayers().put("2", primary);
		polygon.getLayers().put("1", veteran);
		polygon.setTargetedPrimaryLayer(primary);
		polygon.setTargetedVeteranLayer(veteran);
		assertThat(polygon.findPrimaryLayerByProjectionType(ProjectionTypeCode.VETERAN), is(nullValue()));
		assertThat(polygon.getVeteranLayer(), is(nullValue()));
		var messages = polygon.getMessages().stream()
				.filter(m -> m.getKind() == PolygonMessageKind.VETERAN_LAYER_NO_SPECIES).toList();
		assertThat(messages.size(), is(1));
		var message = messages.get(0);
		assertThat(message.getLayer(), is(veteran));
		assertThat(message.getSeverity(), is(MessageSeverityCode.INFORMATION));
		assertThat(message.getReturnCode(), is(ReturnCode.SUCCESS));
		assertThat(
				message.getReportMessageText(),
				is(
						"INFO: Layer \"1\" was identified as the Veteran Layer but contains no species. No vet layer will be used."
				)
		);
	}

	@Test
	void TestPolygonBuilder() {

		var history = new History.Builder().build();
		var polygonReportingInfo = new PolygonReportingInfo.Builder().build();
		var otherVegetationTypes = new HashMap<OtherVegetationTypeCode, HcsvPolygonRecordBean.OtherVegCoverDetails>();
		var nonVegetationTypes = new HashMap<NonVegetationTypeCode, HcsvPolygonRecordBean.NonVegCoverDetails>();
		var doAllowProjectionOfType = new HashMap<ProjectionTypeCode, Boolean>();

		var layers = new HashMap<String, Layer>();
		var layersByProjectionType = new HashMap<ProjectionTypeCode, Layer>();

		var polygon = new Polygon.Builder() //
				.featureId(1) //
				.polygonNumber(2L) //
				.district("D") //
				.mapSheet("M") //
				.mapQuad("Q") //
				.mapSubQuad("SQ") //
				.inventoryStandard(InventoryStandard.FIP) //
				.referenceYear(2000) //
				.yearOfDeath(2020) //
				.isCoastal(true) //
				.forestInventoryZone("A") //
				.becZone("AT") //
				.cfsEcoZone(CfsEcoZoneCode.ArcticCordillera) //
				.nonProductiveDescriptor("NPD") //
				.percentStockable(20.0) //
				.percentStockableDead(20.0) //
				.yieldFactor(20.0) //
				.wereLayerAdjustmentsSupplied(false) //
				.layers(layers) //
				.layerByProjectionType(layersByProjectionType) //
				.history(history) //
				.reportingInfo(polygonReportingInfo) //
				.otherVegetationTypes(otherVegetationTypes) //
				.nonVegetationTypes(nonVegetationTypes) //
				.layerSummarizationMode(LayerSummarizationModeCode.TwoLayer) //
				.doAllowProjection(true) //
				.doAllowProjectionOfType(doAllowProjectionOfType) //
				.build();

		assertThat(
				polygon, allOf(
						hasProperty("featureId", is(1L)), //
						hasProperty("polygonNumber", is(2L)), //
						hasProperty("district", is("D")), //
						hasProperty("mapSheet", is("M")), //
						hasProperty("mapQuad", is("Q")), //
						hasProperty("mapSubQuad", is("SQ")), //
						hasProperty("inventoryStandard", is(InventoryStandard.FIP)), //
						hasProperty("referenceYear", is(2000)), //
						hasProperty("yearOfDeath", is(2020)), //
						hasProperty("isCoastal", is(true)), //
						hasProperty("forestInventoryZone", is("A")), //
						hasProperty("becZone", is("AT")), //
						hasProperty("cfsEcoZone", is(CfsEcoZoneCode.ArcticCordillera)), //
						hasProperty("nonProductiveDescriptor", is("NPD")), //
						hasProperty("percentStockable", is(20.0)), //
						hasProperty("percentStockableDead", is(20.0)), //
						hasProperty("yieldFactor", is(20.0)), //
						hasProperty("wereLayerAdjustmentsSupplied", is(false)), //
						hasProperty("layers", is(layers)), //
						hasProperty("history", is(history)), //
						hasProperty("reportingInfo", is(polygonReportingInfo)), //
						// Cover types that are not supplied are filled in with 0
						hasProperty("otherVegetationTypes", aMapWithSize(OtherVegetationTypeCode.values().length)), //
						hasProperty("nonVegetationTypes", aMapWithSize(NonVegetationTypeCode.values().length)), //
						hasProperty("layerSummarizationMode", is(LayerSummarizationModeCode.TwoLayer)), //
						hasProperty("doAllowProjection", is(true))
				)
		);

		var layer = new Layer.Builder() //
				.layerId("1") //
				.assignedProjectionType(ProjectionTypeCode.PRIMARY) //
				.polygon(polygon).build();

		layers.put(layer.getLayerId(), layer);
		layersByProjectionType.put(ProjectionTypeCode.PRIMARY, layer);

		assertThat(polygon.getLayerByProjectionType(ProjectionTypeCode.PRIMARY), is(layer));
	}

	/**
	 * Cover types that are not supplied default to 0, as in VDYP7. Supplied types keep their values.
	 */
	@Test
	void TestPolygonBuilderMergesSuppliedCoverOverDefaults() {
		var shrub = new HcsvPolygonRecordBean.OtherVegCoverDetails(10, OtherVegetationTypeCode.Shrub);
		var exposedSoil = new HcsvPolygonRecordBean.NonVegCoverDetails("3", 15, NonVegetationTypeCode.ExposedSoil);

		var polygon = new Polygon.Builder() //
				.featureId(1) //
				.otherVegetationTypes(Map.of(OtherVegetationTypeCode.Shrub, shrub)) //
				.nonVegetationTypes(Map.of(NonVegetationTypeCode.ExposedSoil, exposedSoil)) //
				.build();

		var otherVegetationTypes = polygon.getOtherVegetationTypes();
		assertThat(otherVegetationTypes, aMapWithSize(OtherVegetationTypeCode.values().length));
		assertThat(otherVegetationTypes.get(OtherVegetationTypeCode.Shrub), is(shrub));
		assertThat(otherVegetationTypes.get(OtherVegetationTypeCode.Herb).otherVegCoverPercent(), is(0));
		assertThat(otherVegetationTypes.get(OtherVegetationTypeCode.Bryoid).otherVegCoverPercent(), is(0));

		var nonVegetationTypes = polygon.getNonVegetationTypes();
		assertThat(nonVegetationTypes, aMapWithSize(NonVegetationTypeCode.values().length));
		assertThat(nonVegetationTypes.get(NonVegetationTypeCode.ExposedSoil), is(exposedSoil));
		for (var type : NonVegetationTypeCode.values()) {
			if (type != NonVegetationTypeCode.ExposedSoil) {
				assertThat(nonVegetationTypes.get(type).nonVegCoverPercent(), is(0));
			}
		}
	}

	@Nested
	class ToDetailedString {

		private static String line(String label, String value) {
			return String.format("%32s: %s", label, value);
		}

		private static List<String> detailedLines(Polygon polygon) {
			return polygon.toDetailedString().lines().toList();
		}

		private static Layer addLayer(Polygon polygon, String layerId) {
			var layer = new Layer.Builder().polygon(polygon).layerId(layerId).build();
			polygon.getLayers().put(layerId, layer);
			return layer;
		}

		@Test
		void testDefaultPolygonShowsHeaderAndDefaults() {
			var polygon = new Polygon.Builder().build();

			assertThat(
					detailedLines(polygon), is(
							List.of(
									"Polygon 0", //
									line("Polygon Identifier", "'UNK TESTMAP 0 0 0000 0000'"), //
									line("Inventory Standard", "'VRI' (V)"), //
									line("Layer Summarization Mode", "'Unknown' (0)"), //
									line("Forest Inventory Zone", "'N/A'"), //
									line("BEC Zone", "''"), //
									line("Non-Forest Descriptor", "'N/A'"), //
									line("Percent Stockable Land", "'N/A'"), //
									line("Yield Factor", "'1.00'"), //
									line("Feature ID", "'0'"), //
									line("CFS Eco Zone", "'Unknown' (-9)"), //
									line("Is Coastal", "'No'"), //
									line("Percent Stockable Dead", "'N/A'"), //
									line("Year of Death", "'N/A'"), //
									line("Allow Projection", "'Yes'"), //
									line("Allow Primary Projection", "'Yes'"), //
									line("Allow Veteran Projection", "'Yes'"), //
									line("Allow Residual Projection", "'Yes'"), //
									line("Allow Regeneration Projection", "'Yes'"), //
									line("Allow Dead Projection", "'Yes'"), //
									line("Primary Layer", "'None'"), //
									line("Veteran Layer", "'None'"), //
									line("Residual Layer", "'None'"), //
									line("Regeneration Layer", "'None'"), //
									line("Dead Layer", "'None'"), //
									line("Rank 1 Layer", "'None'"), //
									"Layer Info:", //
									"End of Polygon Descriptor."
							)
					)
			);
		}

		@Test
		void testPopulatedPolygonShowsAllAttributes() {
			var polygon = new Polygon.Builder() //
					.featureId(13919428L) //
					.polygonNumber(94833422L) //
					.district("DCR") //
					.mapSheet("093C090") //
					.mapQuad("1") //
					.mapSubQuad("2") //
					.inventoryStandard(InventoryStandard.FIP) //
					.layerSummarizationMode(LayerSummarizationModeCode.TwoLayer) //
					.referenceYear(2000) //
					.yearOfDeath(2010) //
					.isCoastal(true) //
					.forestInventoryZone("C") //
					.becZone("CWH") //
					.cfsEcoZone(CfsEcoZoneCode.MontaneCordillera) //
					.nonProductiveDescriptor("NSR") //
					.percentStockable(85.456) //
					.percentStockableDead(12.344) //
					.yieldFactor(0.956) //
					.build();

			var lines = detailedLines(polygon);

			assertThat(lines.get(0), is("Polygon 13919428"));
			// The year is the measurement year: the later of the reference year and the year of death
			assertThat(lines, hasItem(line("Polygon Identifier", "'DCR 093C090 1 2 94833422 2010'")));
			assertThat(lines, hasItem(line("Inventory Standard", "'FIP' (F)")));
			assertThat(lines, hasItem(line("Layer Summarization Mode", "'TwoLayer' (2)")));
			assertThat(lines, hasItem(line("Forest Inventory Zone", "'C'")));
			assertThat(lines, hasItem(line("BEC Zone", "'CWH'")));
			assertThat(lines, hasItem(line("Non-Forest Descriptor", "'NSR'")));
			assertThat(lines, hasItem(line("Percent Stockable Land", "'85.46'")));
			assertThat(lines, hasItem(line("Yield Factor", "'0.96'")));
			assertThat(lines, hasItem(line("Feature ID", "'13919428'")));
			assertThat(lines, hasItem(line("CFS Eco Zone", "'MontaneCordillera' (14)")));
			assertThat(lines, hasItem(line("Is Coastal", "'Yes'")));
			assertThat(lines, hasItem(line("Percent Stockable Dead", "'12.34'")));
			assertThat(lines, hasItem(line("Year of Death", "'2010'")));
		}

		@Test
		void testLayerInfoUsesLayerDetailedStringIndented() {
			var polygon = new Polygon.Builder().featureId(1).build();
			var layer2 = addLayer(polygon, "2");
			var layer1 = addLayer(polygon, "1");

			var expected = new ArrayList<String>();
			expected.add("Layer Info:");
			for (var layer : List.of(layer1, layer2)) {
				layer.toDetailedString().lines().map(l -> "   " + l).forEach(expected::add);
				expected.add("");
			}
			expected.add("End of Polygon Descriptor.");

			var lines = detailedLines(polygon);
			assertThat(lines, hasItem("Layer Info:"));
			assertThat(lines.subList(lines.indexOf("Layer Info:"), lines.size()), is(expected));
		}

		/** These ids are used since a HashMap iterates over them as "P", "1", which is not layer id order. */
		@Test
		void testLayersAreListedInLayerIdOrder() {
			var polygon = new Polygon.Builder().featureId(1).build();
			var layerP = addLayer(polygon, "P");
			var layer1 = addLayer(polygon, "1");

			var lines = detailedLines(polygon);
			var layerInfo = lines.subList(lines.indexOf("Layer Info:") + 1, lines.size());

			var firstLineOfLayer1 = "   " + layer1.toDetailedString().lines().findFirst().orElseThrow();
			var firstLineOfLayerP = "   " + layerP.toDetailedString().lines().findFirst().orElseThrow();
			assertThat(
					layerInfo.stream().filter(l -> l.equals(firstLineOfLayer1) || l.equals(firstLineOfLayerP)).toList(),
					is(List.of(firstLineOfLayer1, firstLineOfLayerP))
			);
		}

		@Test
		void testSelectedLayerIdsAreShown() {
			var polygon = new Polygon.Builder().featureId(1).build();
			var layer1 = addLayer(polygon, "1");
			var layer2 = addLayer(polygon, "2");
			polygon.setPrimaryLayer(layer1);
			polygon.setVeteranLayer(layer2);
			polygon.setRank1Layer(layer1);

			var lines = detailedLines(polygon);

			assertThat(lines, hasItem(line("Primary Layer", "'1'")));
			assertThat(lines, hasItem(line("Veteran Layer", "'2'")));
			assertThat(lines, hasItem(line("Residual Layer", "'None'")));
			assertThat(lines, hasItem(line("Regeneration Layer", "'None'")));
			assertThat(lines, hasItem(line("Dead Layer", "'None'")));
			assertThat(lines, hasItem(line("Rank 1 Layer", "'1'")));
		}

		@Test
		void testPolygonNumberAndYearAreZeroPadded() {
			var polygon = new Polygon.Builder().polygonNumber(7L).referenceYear(987).build();

			assertThat(detailedLines(polygon), hasItem(line("Polygon Identifier", "'UNK TESTMAP 0 0 0007 0987'")));
		}

		@Test
		void testNullPolygonNumberAndReferenceYearShowUnknown() {
			var polygon = new Polygon.Builder().polygonNumber(null).referenceYear(null).build();

			assertThat(
					detailedLines(polygon), hasItem(line("Polygon Identifier", "'UNK TESTMAP 0 0 Unknown Unknown'"))
			);
		}

		/** The district is never available in HCSV input. */
		@Test
		void testNullDistrictShowsUnk() {
			var polygon = new Polygon.Builder().district(null).build();

			assertThat(detailedLines(polygon), hasItem(line("Polygon Identifier", "'UNK TESTMAP 0 0 0000 0000'")));
		}

		@Test
		void testDisabledProjectionTypeShowsNo() {
			var polygon = new Polygon.Builder().build();
			polygon.disableProjectionsOfType(ProjectionTypeCode.PRIMARY);

			var lines = detailedLines(polygon);

			assertThat(lines, hasItem(line("Allow Projection", "'Yes'")));
			assertThat(lines, hasItem(line("Allow Primary Projection", "'No'")));
			assertThat(lines, hasItem(line("Allow Veteran Projection", "'Yes'")));
			assertThat(lines, hasItem(line("Allow Residual Projection", "'Yes'")));
			assertThat(lines, hasItem(line("Allow Regeneration Projection", "'Yes'")));
			assertThat(lines, hasItem(line("Allow Dead Projection", "'Yes'")));
		}

		@Test
		void testDisallowedProjectionShowsNo() {
			var polygon = new Polygon.Builder().doAllowProjection(false).build();

			assertThat(detailedLines(polygon), hasItem(line("Allow Projection", "'No'")));
		}
	}

	@Nested
	class TweakSpeciesPercentages {
		Polygon polygon;

		Layer layer;

		@BeforeEach
		void setup() {
			polygon = new Polygon.Builder().build();

			layer = new Layer.Builder().polygon(polygon).layerId("Test").build();
		}

		@Test
		void noSpecies() {
			var message = polygon.tweakPercentages(layer);

			// No error

			assertThat(message, notPresent());

			// No change

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(0));
		}

		@Test
		void oneStandExact() {
			var sp64Code = "PL";
			var sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

			var stand = new Stand.Builder() //
					.sp0Code("P") //
					.layer(layer) //
					.build();

			var sp64 = new Species.Builder() //
					.stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(100d) //
					.totalAge(40d) //
					.dominantHeight(20d) //
					.build();

			Species sp0 = new Species.Builder().stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(0) //
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(null);

			stand.addSp64(sp64);
			layer.addSp64(sp64);

			var message = polygon.tweakPercentages(layer);

			// No error

			assertThat(message, notPresent());

			// No change

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(1));
			assertThat(layer.getSp0sAsSupplied().get(0), hasProperty("speciesByPercent", iterableWithSize(1)));
			assertThat(
					layer.getSp0sAsSupplied().get(0).getSpeciesByPercent().get(0),
					hasProperty("speciesPercent", closeTo(100d, 0.1d))
			);

		}

		@Test
		void oneStandSlightlyOver() {
			var sp64Code = "PL";
			var sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

			var stand = new Stand.Builder() //
					.sp0Code("P") //
					.layer(layer) //
					.build();

			var sp64 = new Species.Builder() //
					.stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(100.5d) //
					.totalAge(40d) //
					.dominantHeight(20d) //
					.build();

			Species sp0 = new Species.Builder().stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(0) //
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(null);

			stand.addSp64(sp64);
			layer.addSp64(sp64);

			var message = polygon.tweakPercentages(layer);

			// No error

			assertThat(message, notPresent());

			// Corrected

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(1));
			assertThat(layer.getSp0sAsSupplied().get(0), hasProperty("speciesByPercent", iterableWithSize(1)));
			assertThat(
					layer.getSp0sAsSupplied().get(0).getSpeciesByPercent().get(0),
					hasProperty("speciesPercent", closeTo(100d, 0.1d))
			);

		}

		@Test
		void oneStandSlightlyUnder() {
			var sp64Code = "PL";
			var sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

			var stand = new Stand.Builder() //
					.sp0Code("P") //
					.layer(layer) //
					.build();

			var sp64 = new Species.Builder() //
					.stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(99.75d) //
					.totalAge(40d) //
					.dominantHeight(20d) //
					.build();

			Species sp0 = new Species.Builder().stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(0) //
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(null);

			stand.addSp64(sp64);
			layer.addSp64(sp64);

			var message = polygon.tweakPercentages(layer);

			// No error

			assertThat(message, notPresent());

			// Corrected

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(1));
			assertThat(layer.getSp0sAsSupplied().get(0), hasProperty("speciesByPercent", iterableWithSize(1)));
			assertThat(
					layer.getSp0sAsSupplied().get(0).getSpeciesByPercent().get(0),
					hasProperty("speciesPercent", closeTo(100d, 0.1d))
			);

		}

		@Test
		void oneStandWayOver() {
			var sp64Code = "PL";
			var sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

			var stand = new Stand.Builder() //
					.sp0Code("P") //
					.layer(layer) //
					.build();

			var sp64 = new Species.Builder() //
					.stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(102d) //
					.totalAge(40d) //
					.dominantHeight(20d) //
					.build();

			Species sp0 = new Species.Builder().stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(0) //
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(null);

			stand.addSp64(sp64);
			layer.addSp64(sp64);

			var message = polygon.tweakPercentages(layer);

			// Error

			assertThat(message, present(hasProperty("kind", is(PolygonMessageKind.LAYER_PERCENTAGES_TOO_INACCURATE))));

			// No change

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(1));
			assertThat(layer.getSp0sAsSupplied().get(0), hasProperty("speciesByPercent", iterableWithSize(1)));
			assertThat(
					layer.getSp0sAsSupplied().get(0).getSpeciesByPercent().get(0),
					hasProperty("speciesPercent", closeTo(102, 0.1d))
			);

		}

		@Test
		void oneStandWayUnder() {
			var sp64Code = "PL";
			var sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

			var stand = new Stand.Builder() //
					.sp0Code("P") //
					.layer(layer) //
					.build();

			var sp64 = new Species.Builder() //
					.stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(98d) //
					.totalAge(40d) //
					.dominantHeight(20d) //
					.build();

			Species sp0 = new Species.Builder().stand(stand) //
					.speciesCode(sp64Code) //
					.speciesPercent(0) //
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(null);

			stand.addSp64(sp64);
			layer.addSp64(sp64);

			var message = polygon.tweakPercentages(layer);

			// Error

			assertThat(message, present(hasProperty("kind", is(PolygonMessageKind.LAYER_PERCENTAGES_TOO_INACCURATE))));

			// No change

			assertThat(layer.getSp0sAsSupplied(), iterableWithSize(1));
			assertThat(layer.getSp0sAsSupplied().get(0), hasProperty("speciesByPercent", iterableWithSize(1)));
			assertThat(
					layer.getSp0sAsSupplied().get(0).getSpeciesByPercent().get(0),
					hasProperty("speciesPercent", closeTo(98d, 0.1d))
			);

		}
	}

	@Nested
	class CalculateMissingData {
		Parameters params;
		ProjectionContext context;
		Polygon polygon;
		Layer layer;
		History history;
		String sp64Code = "PL";
		String sp0Code = SiteTool.getSpeciesVDYP7Code(sp64Code);

		Double leadingSpeciesAge = 40d;
		Double leadingSpeciesHeight = 20d;

		// Get minimum Base Config For Polygon Calculation Testing
		Polygon.Builder baseConfig(Polygon.Builder builder) {
			return builder.history(history).district(null /* not available in HCSV input */) //
					.doAllowProjection(true) //
					.doAllowProjectionOfType(GetAllowProjectionOfType()).layers(new HashMap<>());
		}

		// Get minimum Base Config For Polygon Calculation Testing
		Layer.Builder baseConfig(Layer.Builder builder) {
			return builder.assignedProjectionType(ProjectionTypeCode.UNKNOWN).layerId("Test")
					.doSuppressPerHAYields(false).doIncludeWithProjection(true);
		}

		// Get minimum Base Config For Polygon Calculation Testing
		Stand.Builder baseConfig(Stand.Builder builder) {
			return builder //
					.sp0Code("P");
		}

		Species.Builder baseConfigSp64(Species.Builder builder) {
			return builder.speciesCode(sp64Code) //
					.speciesPercent(100d) //
					.totalAge(leadingSpeciesAge) //
					.dominantHeight(leadingSpeciesHeight);
		}

		Species.Builder baseConfigSp0(Species.Builder builder) {
			return builder.speciesCode(sp64Code) //
					.speciesPercent(0);
		}

		static Map<ProjectionTypeCode, Boolean> allowProjectionOfType;

		static Map<ProjectionTypeCode, Boolean> GetAllowProjectionOfType() {
			if (allowProjectionOfType == null) {
				allowProjectionOfType = new EnumMap<ProjectionTypeCode, Boolean>(ProjectionTypeCode.class);
				for (ProjectionTypeCode t : ProjectionTypeCode.values()) {
					allowProjectionOfType.put(t, true);
				}
			}
			return allowProjectionOfType;
		}

		record LayersCase(
				List<ProjectionTypeCode> layerTypes, Map<ProjectionTypeCode, Map<String, Object>> layerParams
		) {
		}

		void addLayerByType(ProjectionTypeCode code, Map<String, Object> params) {
			leadingSpeciesHeight = 10.0;
			leadingSpeciesAge = 50.0;
			var layerBuilder = baseConfig(new Layer.Builder()).layerId("TEST_" + code.name).vdyp7LayerCode(code)
					.polygon(polygon).crownClosure((short) 0); // default can be overidden
			if (params != null) {
				for (var param : params.entrySet()) {
					switch (param.getKey()) {
					case "cc" -> layerBuilder.crownClosure((short) param.getValue());
					case "tph" -> layerBuilder.treesPerHectare((Double) param.getValue());
					case "rankCode" -> layerBuilder.rankCode((String) param.getValue());
					case "ba" -> layerBuilder.basalArea((Double) param.getValue());
					case "ps" -> layerBuilder.percentStockable((Double) param.getValue());
					case "id" -> layerBuilder.layerId((String) param.getValue());
					case "age" -> leadingSpeciesAge = (Double) param.getValue();
					case "height" -> leadingSpeciesHeight = (Double) param.getValue();
					}
				}
			}

			var myLayer = layerBuilder.build();

			setupBaseTestSpecies(myLayer);
			polygon.getLayers().put(myLayer.getLayerId(), myLayer);

			if (code == ProjectionTypeCode.VETERAN && (Boolean) params.getOrDefault("force", false)) {
				polygon.setTargetedVeteranLayer(myLayer);
			}

			if ("1".equals(myLayer.getRankCode())) {
				polygon.setRank1Layer(myLayer);
			}
			switch (code) {
			case DEAD:
				polygon.assignDeadLayer(myLayer, 1950, myLayer.getPercentStockable());
				break;
			case RESIDUAL:
				polygon.setResidualLayer(myLayer);
				break;
			case REGENERATION:
				polygon.setRegenerationLayer(myLayer);
				break;
			}
		}

		@BeforeEach
		void setup() throws AbstractProjectionRequestException {
			history = new History.Builder().build();
			params = new Parameters().ageStart(0).ageEnd(100);
			context = new ProjectionContext(ProjectionRequestKind.HCSV, "Test", params, false);
		}

		void setupBaseTestSpecies(Layer layer) {
			var stand = baseConfig(new Stand.Builder())//
					.layer(layer) //
					.build();

			var sp64 = baseConfigSp64(new Species.Builder().stand(stand)) //
					.build();

			Species sp0 = baseConfigSp0(new Species.Builder().stand(stand))//
					.build();
			stand.addSpeciesGroup(sp0, layer.getSp0sAsSupplied().size());
			layer.addStand(stand);

			sp64.calculateUndefinedFieldValues(context);

			stand.addSp64(sp64);
			layer.addSp64(sp64);
		}

		@Nested
		class EstimateYieldFactor {

			static Stream<Arguments> yieldFactors() {
				return Stream.of(
						Arguments.of(0.5, 0.5), Arguments.of(1.0, 1.0), Arguments.of(0.0, 1.0), Arguments.of(null, 1.0)
				);
			}

			@ParameterizedTest
			@MethodSource("yieldFactors")
			void testExplicitYieldFactor(Double providedYield, Double expectedYield) throws PolygonValidationException {

				polygon = baseConfig(new Polygon.Builder()).yieldFactor(providedYield).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 2)
						.vdyp7LayerCode(ProjectionTypeCode.PRIMARY).build();

				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getYieldFactor(), is(expectedYield));

			}

			static Stream<Arguments> fipYieldFactors() {
				return Stream.of(
						Arguments.of((short) 13, 0.13), Arguments.of((short) 50, 0.5), Arguments.of((short) 51, 0.5),
						Arguments.of((short) 75, 0.5)
				);
			}

			@ParameterizedTest
			@MethodSource("fipYieldFactors")
			void testUndefinedFIPYieldFactor(Short crownClosure, Double expectedYield)
					throws PolygonValidationException {

				polygon = baseConfig(new Polygon.Builder()).yieldFactor(null).nonProductiveDescriptor("NSP")
						.inventoryStandard(InventoryStandard.FIP).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure(crownClosure).build();
				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getYieldFactor(), is(expectedYield));

			}
		}

		@Nested
		class EstimateStockability {

			@Test
			void testEstimateWithExplicitValue() throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).percentStockable(50d).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 50).build();

				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), is(50d));

			}

			@Test
			void testEstimateWithDeadLayer() throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 50).build();

				setupBaseTestSpecies(layer);

				var deadLayer = baseConfig(new Layer.Builder()).layerId("DEAD").isDeadLayer(true).yearOfDeath(2000)
						.polygon(polygon).build();

				polygon.getLayers().put(layer.getLayerId(), layer);
				polygon.getLayers().put(deadLayer.getLayerId(), deadLayer);

				polygon.assignDeadLayer(deadLayer, 2000, 25.0);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), is(85d));
			}

			@Test
			void testPrimaryLayerNoLeadingSpecies() throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 50).build();

				polygon.getLayers().put(layer.getLayerId(), layer);

				assertThrows(PolygonValidationException.class, () -> polygon.doCompleteDefinition(context));
			}

			static Stream<Arguments> disturbedValues() {
				return Stream.of(
						Arguments.of(2000, 2000, 95.71), // equal years no years value for calculation
						Arguments.of(2000, 2010, 90.22), // measurement year < disturbance use age
						Arguments.of(2000, 1990, 95.71), // 10 years
						Arguments.of(2000, 1980, 95.71), // 20 years
						Arguments.of(2000, 1970, 92.82), // 30 years
						Arguments.of(2000, 1960, 90.22), // 40 years
						Arguments.of(2000, 1950, 90.22) // 50 years capped to 40 years (age)
				);
			}

			@ParameterizedTest
			@MethodSource("disturbedValues")
			void testSilvicultureDisturbanceHistory(int measurementYear, int disturbanceStartYear, Double expected)
					throws PolygonValidationException {
				history = new History.Builder().disturbanceStartYear(disturbanceStartYear)
						.silvicultureBase(SilviculturalBaseCode.DISTURBED).build();

				polygon = baseConfig(new Polygon.Builder()).history(history).referenceYear(measurementYear).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 50).build();

				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), closeTo(expected, 0.01d));
			}

			static Stream<Arguments> p1AgeValues() {
				return Stream.of(
						Arguments.of(Vdyp7Constants.YEAR_LIMIT / 2, 95.71), // less than YEAR_LIMIT
						Arguments.of(Vdyp7Constants.YEAR_MAX * 2, 71.42), // greater than YEAR_MAX
						Arguments.of(Vdyp7Constants.YEAR_LIMIT, 95.71), // precisely year limit
						Arguments.of(Vdyp7Constants.YEAR_LIMIT + Vdyp7Constants.YEAR_HALF, 81.42), // exponent of
																									// exactly 1
						Arguments.of(199, 71.42)// designed to illicit neg lp1
				);
			}

			@ParameterizedTest
			@MethodSource("p1AgeValues")
			void testP1Calculations(double age, double expected) throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 50).build();

				leadingSpeciesAge = age;
				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), closeTo(expected, 0.01d));
			}

			@Test
			void testInvalidCCCauseNoPercentUnaccounted() throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 100).build();

				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), closeTo(100, 0.01d));
			}

			@Test
			void testFIPNonProductiveNominalStockability() throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).yieldFactor(0.001) // force non productive FIP calculation
																				// under 1
						.nonProductiveDescriptor("NSP").inventoryStandard(InventoryStandard.FIP).build();

				layer = baseConfig(new Layer.Builder()).polygon(polygon).crownClosure((short) 1).build();
				setupBaseTestSpecies(layer);

				polygon.getLayers().put(layer.getLayerId(), layer);

				polygon.doCompleteDefinition(context);

				assertThat(polygon.getPercentStockable(), is(1.0));
			}
		}

		@Nested
		class DetermineStockabilityForProjectionType {
			@BeforeEach
			void setup() {
				try {
					history = new History.Builder().build();
					params = new Parameters().ageStart(0).ageEnd(100);
					context = new ProjectionContext(ProjectionRequestKind.HCSV, "Test", params, false);
				} catch (AbstractProjectionRequestException e) {
					// No action
				}
				polygon = baseConfig(new Polygon.Builder()).percentStockable(85.0).percentStockableDead(0.0).build();
			}

			static Stream<Arguments> determinePolygonStockabilityCases() {
				return Stream.of(
						Arguments.of(
								new LayersCase(
										// Happy Path
										ProjectionTypeCode.ACTUAL_PROJECTION_TYPES_LIST,
										Map.of(
												ProjectionTypeCode.VETERAN,
												Map.of(
														"id", "1", "cc", (short) 5, "ba", 20.0, "tph", 20.0, "age",
														141.0, "height", 11.0
												), ProjectionTypeCode.PRIMARY, Map.of("rankCode", "1", "ba", 40.0),
												ProjectionTypeCode.RESIDUAL, Map.of("ba", 20.0),
												ProjectionTypeCode.DEAD, Map.of("ps", 10.0)
										)
								),
								Map.of(
										ProjectionTypeCode.PRIMARY, 42.0, ProjectionTypeCode.VETERAN, 5.0,
										ProjectionTypeCode.RESIDUAL, 21.0, ProjectionTypeCode.DEAD, 8.5,
										ProjectionTypeCode.REGENERATION, 8.5
								)
						),
						Arguments.of(
								new LayersCase(
										// Nominal Dead
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.DEAD),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.DEAD, Map.of("ps", 0.0, "cc", (short) 11)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 84.0, ProjectionTypeCode.DEAD, 1.0)
						),
						Arguments.of(
								new LayersCase(
										// Nominal Regeneration
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.REGENERATION),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.REGENERATION, Map.of("ps", 0.0, "cc", (short) 11)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 84.0, ProjectionTypeCode.REGENERATION, 1.0)
						),
						Arguments.of(
								new LayersCase(
										// Nominal Veteran
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.VETERAN,
												Map.of(
														"force", true, "cc", (short) 0, "ba", 20.0, "tph", 20.0, "age",
														141.0, "height", 11.0, "rankCode", "1"
												)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 84.0, ProjectionTypeCode.VETERAN, 1.0)
						),
						Arguments.of(
								new LayersCase(
										// Nominal Residual
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.RESIDUAL),
										Map.of(
												ProjectionTypeCode.PRIMARY,
												Map.of("ps", 10.0, "cc", (short) 11, "ba", 100.0),
												ProjectionTypeCode.RESIDUAL, Map.of("cc", (short) 11, "ba", 1.0)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 1.0, ProjectionTypeCode.RESIDUAL, 0.84158)
						),
						Arguments.of(
								new LayersCase(
										// Nominal Primary
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.RESIDUAL),
										Map.of(
												ProjectionTypeCode.RESIDUAL,
												Map.of("ps", 10.0, "cc", (short) 11, "ba", 100.0),
												ProjectionTypeCode.PRIMARY, Map.of("cc", (short) 11, "ba", 1.0)
										)
								), Map.of(ProjectionTypeCode.RESIDUAL, 84.15, ProjectionTypeCode.PRIMARY, 1.0)
						),
						Arguments.of(
								new LayersCase(
										// non basal area primary without dead
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.RESIDUAL),
										Map.of(
												ProjectionTypeCode.PRIMARY,
												Map.of("ps", 10.0, "cc", (short) 11, "ba", 100.0),
												ProjectionTypeCode.RESIDUAL, Map.of("cc", (short) 11)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 84.0, ProjectionTypeCode.RESIDUAL, 1.0)
						),
						Arguments.of(
								new LayersCase(
										// non basal area primary with dead
										List.of(
												ProjectionTypeCode.PRIMARY, ProjectionTypeCode.RESIDUAL,
												ProjectionTypeCode.DEAD
										),
										Map.of(
												ProjectionTypeCode.PRIMARY,
												Map.of("ps", 10.0, "cc", (short) 11, "ba", 100.0),
												ProjectionTypeCode.RESIDUAL, Map.of("cc", (short) 11),
												ProjectionTypeCode.DEAD, Map.of("ps", 10.0)
										)
								),
								Map.of(
										ProjectionTypeCode.PRIMARY, 68.0, ProjectionTypeCode.RESIDUAL, 8.5,
										ProjectionTypeCode.DEAD, 8.5
								)
						),
						Arguments.of(
								new LayersCase(
										// nominal no residual Primary
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.DEAD),
										Map.of(
												ProjectionTypeCode.PRIMARY,
												Map.of("ps", 10.0, "cc", (short) 11, "ba", 100.0),
												ProjectionTypeCode.DEAD, Map.of("ps", 100.0) // invalid but potentially
																								// accepted value
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 1.0, ProjectionTypeCode.DEAD, 85.0)
						),
						Arguments.of(
								new LayersCase(
										// no residual Primary
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("cc", (short) 11),
												ProjectionTypeCode.VETERAN,
												Map.of(
														"cc", (short) 10, "ba", 20.0, "tph", 20.0, "age", 141.0,
														"height", 11.0, "id", "1"
												) // invalid but potentially accepted value
										)
								), Map.of(ProjectionTypeCode.PRIMARY, 75.0, ProjectionTypeCode.VETERAN, 10.0)
						)
				);
			}

			@ParameterizedTest
			@MethodSource("determinePolygonStockabilityCases")
			void testDetermineStockability(LayersCase testCase, Map<ProjectionTypeCode, Double> expectedValues)
					throws PolygonValidationException {
				for (ProjectionTypeCode code : testCase.layerTypes) {
					addLayerByType(code, testCase.layerParams.getOrDefault(code, null));
				}
				polygon.doCompleteDefinition(context);
				assertThat(
						polygon.determineStockabilityByProjectionType(ProjectionTypeCode.PRIMARY),
						closeTo(expectedValues.getOrDefault(ProjectionTypeCode.PRIMARY, 0.0), 0.01d)
				);
				assertThat(
						polygon.determineStockabilityByProjectionType(ProjectionTypeCode.VETERAN),
						closeTo(expectedValues.getOrDefault(ProjectionTypeCode.VETERAN, 0.0), 0.01d)
				);
				assertThat(
						polygon.determineStockabilityByProjectionType(ProjectionTypeCode.RESIDUAL),
						closeTo(expectedValues.getOrDefault(ProjectionTypeCode.RESIDUAL, 0.0), 0.01d)
				);
				assertThat(
						polygon.determineStockabilityByProjectionType(ProjectionTypeCode.DEAD),
						closeTo(expectedValues.getOrDefault(ProjectionTypeCode.DEAD, 0.0), 0.01d)
				);
				assertThat(
						polygon.determineStockabilityByProjectionType(ProjectionTypeCode.REGENERATION),
						closeTo(expectedValues.getOrDefault(ProjectionTypeCode.REGENERATION, 0.0), 0.01d)
				);
				assertThat(polygon.determineStockabilityByProjectionType(ProjectionTypeCode.UNKNOWN), is(0.0));
			}
		}

		@Nested
		class SelectPrimaryAndVeteranLayers {
			@BeforeEach
			void setup() {
				try {
					history = new History.Builder().build();
					params = new Parameters().ageStart(0).ageEnd(100);
					context = new ProjectionContext(ProjectionRequestKind.HCSV, "Test", params, false);
				} catch (AbstractProjectionRequestException e) {
					// No action
				}
			}

			static Stream<Arguments> selectImportantLayersCases() {
				return Stream.of(
						Arguments.of(
								// FIP Veteran layer CC too high
								InventoryStandard.FIP,
								new LayersCase(
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY,
												Map.of("ps", 10.0, "cc", (short) 11, "rankcode", "1"),
												ProjectionTypeCode.VETERAN,
												Map.of(
														"cc", (short) 10, "ba", 20.0, "tph", 20.0, "age", 141.0,
														"height", 11.0
												)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, true)
						),
						Arguments.of(
								// rank code disqualify veeran
								InventoryStandard.FIP,
								new LayersCase(
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.VETERAN,
												Map.of(
														"cc", (short) 10, "ba", 20.0, "tph", 20.0, "age", 141.0,
														"height", 11.0, "id", "1", "rankcode", "1"
												)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, true)
						),
						Arguments.of(
								// Valid setup
								InventoryStandard.FIP,
								new LayersCase(
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.VETERAN,
												Map.of(
														"cc", (short) 5, "ba", 20.0, "tph", 20.0, "age", 141.0,
														"height", 11.0, "id", "1"
												)
										)
								), Map.of(ProjectionTypeCode.PRIMARY, true, ProjectionTypeCode.VETERAN, true)
						),
						Arguments.of(
								// Targetted veteran
								InventoryStandard.FIP,
								new LayersCase(
										List.of(ProjectionTypeCode.PRIMARY, ProjectionTypeCode.VETERAN),
										Map.of(
												ProjectionTypeCode.PRIMARY, Map.of("ps", 10.0, "cc", (short) 11),
												ProjectionTypeCode.VETERAN,
												Map.of("force", true, "cc", (short) 5, "height", 11.0, "id", "1")
										)
								), Map.of(ProjectionTypeCode.PRIMARY, true, ProjectionTypeCode.VETERAN, true)
						)

				);
			}

			@ParameterizedTest
			@MethodSource("selectImportantLayersCases")
			void testSelectImportantLayers(
					InventoryStandard inventory, LayersCase testCase, Map<ProjectionTypeCode, Boolean> expectedExists
			) throws PolygonValidationException {
				polygon = baseConfig(new Polygon.Builder()).inventoryStandard(inventory).percentStockable(85.0)
						.percentStockableDead(0.0).build();

				for (ProjectionTypeCode code : testCase.layerTypes) {
					addLayerByType(code, testCase.layerParams.getOrDefault(code, null));
				}
				polygon.doCompleteDefinition(context);
				assertThat(
						polygon.getPrimaryLayer() != null,
						is(expectedExists.getOrDefault(ProjectionTypeCode.PRIMARY, false))
				);
				assertThat(
						polygon.getVeteranLayer() != null,
						is(expectedExists.getOrDefault(ProjectionTypeCode.VETERAN, false))
				);
			}
		}
	}
}
