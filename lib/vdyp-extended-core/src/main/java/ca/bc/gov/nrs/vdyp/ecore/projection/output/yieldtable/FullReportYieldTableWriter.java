package ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.application.VdypComponent;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.MessageSeverityCode;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.projection.PolygonProjectionState;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionContext;
import ca.bc.gov.nrs.vdyp.ecore.projection.RunProcessingMessages;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Layer;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.LayerReportingInfo;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.PolygonMessage;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Species;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Stand;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.GrowthModelCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.InventoryStandard;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProcessingModeCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.ecore.utils.Utils;
import ca.bc.gov.nrs.vdyp.si32.site.SiteTool;
import ca.bc.gov.nrs.vdyp.si32.vdyp.SP0Name;
import ca.bc.gov.nrs.vdyp.sindex.Sindxdll;
import ca.bc.gov.nrs.vdyp.sindex.enumerations.SiteIndexEquation;

/**
 * Write a yield table in the format required by Input Model Parameters Report. This class makes some assumptions that
 * it will only be run for a single polygon and layer as that is how the Inpt Model Parameters Report is run
 */
class FullReportYieldTableWriter extends YieldTableWriter<TextYieldTableRowValuesBean> {

	public static final String YIELD_TABLE_FILE_NAME = "YieldReport.txt";
	private static final Logger logger = LoggerFactory.getLogger(FullReportYieldTableWriter.class);
	private static final String NOT_USED = "<Not Used>";

	private final ProjectionContext context;

	private OutputStream outputStream;
	private TextFileTable textFileTable;

	private Map<String, CulminationValue> culminationValuesByType = new HashMap<>();
	private boolean writeTopHeader = true;

	private class TextFileTable {
		private class Column {
			private final String[] headerWords;
			private final int width;
			private final String format;
			private final boolean included;
			private final String superHeader;
			private final String header;

			Column(String header, int width, String format, boolean included, String superHeader) {
				this.header = header;
				this.width = width;
				this.format = format;
				this.included = included;
				this.superHeader = superHeader;
				this.headerWords = header.split(" ");
			}

			public String[] headerWords() {
				return headerWords;
			}

			public String superHeader() {
				return superHeader;
			}

			public int width() {
				return width;
			}

			public String format() {
				return format;
			}

			public boolean included() {
				return included;
			}
		}

		int longestHeaderLength = 0;
		List<Column> columns = new ArrayList<>();
		List<Object> currentRow;

		public void addBreakColumn(boolean included) {
			addColumn("|", 1, "|", included);
		}

		public void addColumn(String header, int width, String format) {
			addColumn(header, width, format, true);
		}

		public void addColumn(String header, int width, String format, boolean included) {
			addColumn(header, width, format, included, null);
		}

		public void addColumn(String header, int width, String format, boolean included, String superHeader) {
			Column column = new Column(
					header, width, format.equals("|") ? format : format + " ", included, superHeader
			);
			if (column.headerWords.length > longestHeaderLength)
				longestHeaderLength = column.headerWords.length;

			columns.add(column);
		}

		public void startNewRow() {
			currentRow = new ArrayList<>();
		}

		public void addCellAsDouble(Object value) {
			if (value == null) {
				addCell(null);
			} else {
				addCell(Double.parseDouble(value.toString()));
			}
		}

		public void addCellAsInteger(Object value) {
			if (value == null) {
				addCell(null);
			} else {
				addCell(Integer.parseInt(value.toString()));
			}
		}

		public void addCell(Object value) {
			if (currentRow == null) {
				throw new IllegalStateException("Cannot add cell data before starting a new row");
			}
			int colIndex = currentRow.size();
			if (colIndex >= columns.size()) {
				throw new IllegalStateException(
						"Cannot add cell data for column index " + colIndex
								+ " as it exceeds the number of defined columns: " + columns.size()
				);
			}
			Column column = columns.get(colIndex);
			if (!column.included() || column.headerWords()[0].equals("|")) {
				currentRow.add(null);
				if (column.headerWords()[0].equals("|"))
					addCell(value); // if this is a break column, we add the value to the next column
			} else {
				currentRow.add(value);
			}
		}

		public void printTableHeader() throws YieldTableGenerationException {
			StringBuilder sb;
			int lineLength = 0;
			String currentSuperHeader = null;
			int numColumns = columns.size();
			for (int endOffset = longestHeaderLength; endOffset >= 1; endOffset--) {
				sb = new StringBuilder();
				for (int colIndex = 0; colIndex < numColumns; colIndex++) {
					Column column = columns.get(colIndex);
					if (column.included()) {
						String[] headerWords = column.headerWords();
						int width = column.width();
						boolean isBreak = headerWords[0].equals("|");
						int useIndex = isBreak ? 0 : headerWords.length - endOffset;
						String headerRowWord;
						// Super header logic NOTE assumes that super headers occur at the same depth for all super
						// header columns
						if (useIndex == -1 && column.superHeader() != null) {
							if (column.superHeader().equals(currentSuperHeader)) {
								// we have accounted for this super header already skip this column at this depth
								continue;
							} else {
								currentSuperHeader = column.superHeader();
								// read ahead for the total width
								for (int ahead = colIndex + 1; ahead < numColumns; ahead++) {
									if (!currentSuperHeader.equals(columns.get(ahead).superHeader())) {
										break;
									}
									width += columns.get(ahead).width() + 1; // +1 for the space
								}
							}
							headerRowWord = column.superHeader();
						} else {
							headerRowWord = useIndex >= 0 ? headerWords[useIndex] : " ".repeat(width);

						}
						int padChars = width - headerRowWord.length();
						if (padChars > 0) {
							int leftPadChars = padChars / 2;
							int rightPadChars = padChars - leftPadChars;
							headerRowWord = " ".repeat(leftPadChars) + headerRowWord + " ".repeat(rightPadChars);
						}
						sb.append(headerRowWord.replaceAll("_", " "));
						if (!isBreak) {
							sb.append(" ");
						}
					}
				}
				lineLength = sb.length();
				doWrite(sb + "\n");
			}
			doWrite("-".repeat(lineLength) + "\n");

		}

		public void printRow() throws YieldTableGenerationException {
			try {
				int numColumns = columns.size();
				for (int j = 0; j < numColumns; j++) {
					Column column = columns.get(j);
					if (column.included() && currentRow.size() > j) {
						Object cellData = currentRow.get(j);
						if (cellData == null && !column.format().equals("|")) {
							doWrite(" ".repeat(column.width() + 1));
						} else {
							doWrite(column.format(), cellData);
						}
					}
				}
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			doWrite("\n");
		}
	}

	private FullReportYieldTableWriter(ProjectionContext context, OutputStream outputStream, Path yieldTableFilePath) {
		super(TextYieldTableRowValuesBean.class, yieldTableFilePath);

		this.context = context;
		this.outputStream = outputStream;
		this.textFileTable = new TextFileTable();
	}

	public static FullReportYieldTableWriter of(ProjectionContext context) throws YieldTableGenerationException {

		Path yieldTableFilePath = Path.of(context.getExecutionFolder().toString(), YIELD_TABLE_FILE_NAME);

		FullReportYieldTableWriter writer;
		try {
			yieldTableFilePath = Files.createFile(yieldTableFilePath);
			OutputStream os = Files.newOutputStream(yieldTableFilePath);
			writer = new FullReportYieldTableWriter(context, os, yieldTableFilePath);
		} catch (IOException e) {
			throw new YieldTableGenerationException(e);
		}

		return writer;
	}

	@Override
	public void startNewRecord() {
		super.startNewRecord();
		textFileTable.startNewRow();
	}

	protected Double getMAI(String value, int currentAge) {
		if (value == null || currentAge <= 0) {
			return null;
		}
		return Double.parseDouble(value) / currentAge;
	}

	@Override
	protected void writeRecord(YieldTableRowContext rowContext) throws YieldTableGenerationException {

		try {
			int currentAge = rowContext.getCurrentTableAge();
			textFileTable.addCellAsInteger(currentRecord.getTotalAge()); // TOT AGE
			textFileTable.addCellAsDouble(currentRecord.getDominantHeight()); // Height
			textFileTable.addCellAsDouble(currentRecord.getSecondaryHeight()); // Secondary Height
			textFileTable.addCellAsDouble(currentRecord.getLoreyHeight()); /// lorey Height
			textFileTable.addCellAsDouble(currentRecord.getDiameter());// "Quad Stnd DIA (cm)";
			textFileTable.addCellAsDouble(currentRecord.getBasalArea());// "BA (m**2/ha)");//Basal Area
			textFileTable.addCellAsDouble(currentRecord.getTreesPerHectare());// TPH

			textFileTable.addCellAsDouble(currentRecord.getWholeStemVolume()); // whole stem volume
			textFileTable.addCell(getMAI(currentRecord.getWholeStemVolume(), currentAge)); // whole Stem Volume MAI

			textFileTable.addCellAsDouble(currentRecord.getCloseUtilizationVolume()); // close util volume
			textFileTable.addCell(getMAI(currentRecord.getCloseUtilizationVolume(), currentAge)); // close util MAI

			textFileTable.addCellAsDouble(currentRecord.getCuVolumeLessDecay()); // Net decay valume
			textFileTable.addCell(getMAI(currentRecord.getCuVolumeLessDecay(), currentAge)); // Net decay valume MAI

			textFileTable.addCellAsDouble(currentRecord.getCuVolumeLessDecayWastage()); // Net decay wastage
			// volume
			textFileTable.addCell(getMAI(currentRecord.getCuVolumeLessDecayWastage(), currentAge)); // Net decay
			// wastage MAI

			textFileTable.addCellAsDouble(currentRecord.getCuVolumeLessDecayWastageBreakage()); // close util
			// less decay
			// wastage and
			// breakage
			// volume
			textFileTable.addCell(getMAI(currentRecord.getCuVolumeLessDecayWastageBreakage(), currentAge)); // FIX ME
																											// close
			// util less
			// decay wastage
			// and breakage
			// MAI

			textFileTable.addCellAsDouble(currentRecord.getCfsBiomassStem()); // CFS Stem Biomass
			textFileTable.addCellAsDouble(currentRecord.getCfsBiomassBark()); // CFS Bark Biomass
			textFileTable.addCellAsDouble(currentRecord.getCfsBiomassBranch()); // CFS Branch Biomass
			textFileTable.addCellAsDouble(currentRecord.getCfsBiomassFoliage()); // CFS Foliage Biomass

			/*
			 * boolean includeSpeciesComposition = false; for(int specIndex = 0; specIndex < 7; specIndex++) {
			 * textFileTable.addColumn("Sp" + (specIndex + 1) + " Code", 3, includeSpeciesComposition); }
			 */
		} catch (Exception e) {
			throw new YieldTableGenerationException(
					rowContext.getPolygon().getFeatureId(), "Error writing yield table record", e
			);
		}
		// Print out all the relevant information
		textFileTable.printRow();
	}

	private String centerString(String ogString, int numCharacters) {
		int padding = numCharacters - ogString.length();
		return " ".repeat(padding / 2) + ogString;
	}

	Polygon lastPolygonForTrailer;

	@Override
	public void writePolygonTableHeader(
			Polygon polygon, Optional<LayerReportingInfo> layerReportingInfo, boolean doGenerateDetailedTableHeader,
			Integer yieldTableCount
	) throws YieldTableGenerationException {

		lastPolygonForTrailer = polygon;
		if (writeTopHeader) {
			writeTopHeader = false;
			int lineChars = 80;
			StringBuilder titleLine = new StringBuilder();
			String title = context.getParams().getReportTitle();
			if (lineChars >= title.length()) {
				doWrite(centerString(title, lineChars));
			} else {
				String[] titleWords = title.split(" ");
				for (String word : titleWords) {
					if (titleLine.length() + word.length() + 1 > lineChars) {
						doWrite(centerString(titleLine.toString() + "\n", lineChars));
						titleLine = new StringBuilder();
					}
					titleLine.append(word).append(" ");
				}
				if (!titleLine.isEmpty()) {
					doWrite(centerString(titleLine.toString(), lineChars));
				}
			}
			doWrite("\n\n");

			doWrite(centerString("VDYP Yield Table\n", lineChars));
			Layer layer = polygon.getPrimaryLayer();
			titleLine = new StringBuilder();
			List<Species> speciesList = layer.getSp64sAsSupplied();
			for (int i = 0; i < speciesList.size(); i++) {
				Species species = speciesList.get(i);
				String append = SiteTool.getSpeciesFullName(species.getSpeciesCode()) + " ("
						+ species.getSpeciesPercent() + "%)" + (i < speciesList.size() - 1 ? ", " : "");
				if (titleLine.length() + append.length() > lineChars) {
					doWrite("%s\n", centerString(titleLine.toString(), lineChars));
					titleLine = new StringBuilder();
				}
				titleLine.append(append);
			}
			if (!titleLine.isEmpty()) {
				doWrite("%s\n", centerString(titleLine.toString(), lineChars));
			}
			doWrite("\n");
		}

		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_CULMINATION_VALUES)) {
			writeCulminationValues();
		}

		doWrite("\n");
		textFileTable = new TextFileTable();
		dominantSpeciesAges.clear(); // If we are starting a new polygon header for soem reason we need to clear the
										// dominant heights

		var params = context.getParams();
		textFileTable.addColumn("TOT AGE", 3, "%3d");
		textFileTable.addColumn("Site HT (m)", 4, "%4.1f");
		textFileTable.addColumn(
				"Scnd HT (m)", 4, "%4.1f",
				params.containsOption(ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE)
		);
		textFileTable.addColumn("Lorey HT (m)", 5, "%5.1f");
		textFileTable.addColumn("Quad Stnd DIA (cm)", 4, "%4.1f");
		textFileTable.addColumn("BA (m**2/ha)", 9, "%9.1f");
		textFileTable.addColumn("TPH (trees/ha)", 10, "%10.0f");

		boolean showBioMassColumns = isCurrentlyWritingCategory(YieldTable.Category.CFSBIOMASS);
		boolean showMofVolumeColumns = isCurrentlyWritingCategory(YieldTable.Category.LAYER_MOFVOLUMES);
		boolean includeMAI = params.containsOption(ExecutionOption.REPORT_INCLUDE_VOLUME_MAI);
		boolean showStemVolume = showMofVolumeColumns
				&& params.containsOption(ExecutionOption.REPORT_INCLUDE_WHOLE_STEM_VOLUME);
		textFileTable.addBreakColumn(showMofVolumeColumns);
		textFileTable.addColumn(
				(includeMAI ? "" : "Whole Stem ") + "VOLUME (m**3/ha)", 11, "%11.1f", showStemVolume,
				includeMAI ? "Whole Stem" : null
		);
		textFileTable.addColumn("MAI (m**3/ha)", 11, "%11.1f", showStemVolume && includeMAI, "Whole Stem");

		boolean showCloseUtilization = showBioMassColumns || (showMofVolumeColumns
				&& params.containsOption(ExecutionOption.REPORT_INCLUDE_CLOSE_UTILIZATION_VOLUME));
		textFileTable.addBreakColumn(showCloseUtilization);
		textFileTable.addColumn(
				(includeMAI ? "" : "Close Utilization ") + "VOLUME (m**3/ha)", 11, "%11.1f", showCloseUtilization,
				includeMAI ? "Close Utilization" : null
		);
		textFileTable.addColumn("MAI (m**3/ha)", 11, "%11.1f", showCloseUtilization && includeMAI, "Close Utilization");

		boolean showNetDecayVolume = showMofVolumeColumns
				&& params.containsOption(ExecutionOption.REPORT_INCLUDE_NET_DECAY_VOLUME);
		textFileTable.addBreakColumn(showNetDecayVolume);
		textFileTable.addColumn(
				(includeMAI ? "" : "Net Decay ") + "VOLUME (m**3/ha)", 11, "%11.1f", showNetDecayVolume,
				includeMAI ? "Net Decay" : null
		);
		textFileTable.addColumn("MAI (m**3/ha)", 11, "%11.1f", showNetDecayVolume && includeMAI, "Net Decay");

		boolean showNetDecayWastageVolume = showMofVolumeColumns
				&& params.containsOption(ExecutionOption.REPORT_INCLUDE_ND_WASTE_VOLUME);
		textFileTable.addBreakColumn(showNetDecayWastageVolume);
		textFileTable.addColumn(
				(includeMAI ? "" : "Net_Decay and_Waste ") + "VOLUME (m**3/ha)", 11, "%11.1f",
				showNetDecayWastageVolume, includeMAI ? "Net Decay and Waste" : null
		);
		textFileTable.addColumn(
				"MAI (m**3/ha)", 11, "%11.1f", showNetDecayWastageVolume && includeMAI, "Net Decay and Waste"
		);

		boolean showMofVolumeBreakageColumns = showMofVolumeColumns
				&& params.containsOption(ExecutionOption.REPORT_INCLUDE_ND_WAST_BRKG_VOLUME);
		textFileTable.addBreakColumn(showMofVolumeBreakageColumns);
		textFileTable.addColumn(
				(includeMAI ? "" : "Net_Decay Waste,_Brkg ") + "VOLUME (m**3/ha)", 11, "%11.1f",
				showMofVolumeBreakageColumns, includeMAI ? "Net Decay Waste, Brkg" : null
		);
		textFileTable.addColumn(
				"MAI (m**3/ha)", 11, "%11.1f", showMofVolumeBreakageColumns && includeMAI, "Net Decay Waste, Brkg"
		);

		textFileTable.addBreakColumn(showBioMassColumns);
		textFileTable.addColumn("Stem (tons/ha)", 12, "%12.1f", showBioMassColumns, "CFS Biomass");
		textFileTable.addColumn("Bark (tons/ha)", 12, "%12.1f", showBioMassColumns, "CFS Biomass");
		textFileTable.addColumn("Branch (tons/ha)", 12, "%12.1f", showBioMassColumns, "CFS Biomass");
		textFileTable.addColumn("Foliage (tons/ha)", 12, "%12.1f", showBioMassColumns, "CFS Biomass");

		/*
		 * Waiting to see if the Species composition option is dropped from this report TODO species Composition boolean
		 * includeSpeciesComposition = false; textFileTable.addColumn("|", 1, "|", includeSpeciesComposition); for(int
		 * specIndex = 0; specIndex < 7; specIndex++) { textFileTable.addColumn((specIndex + 1), 3, "%2.1f",
		 * includeSpeciesComposition, "Spec Composition"); }
		 */

		// Print out all the relevant information
		textFileTable.printTableHeader();

	}

	private void writeCulminationValues() throws YieldTableGenerationException {
		boolean includeMai = context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_VOLUME_MAI);
		doWrite("\n\n");
		doWrite(centerString("CULMINATION VALUES\n\n", 80));
		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_WHOLE_STEM_VOLUME)) {
			writeCulminationValue("Whole Stem", culminationValuesByType.get("WholeStemVolume"), includeMai);
		}
		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_CLOSE_UTILIZATION_VOLUME)) {
			writeCulminationValue(
					"Close Utilization", culminationValuesByType.get("CloseUtilizationVolume"), includeMai
			);
		}
		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_NET_DECAY_VOLUME)) {
			writeCulminationValue("Decay Only", culminationValuesByType.get("CuVolumeLessDecay"), includeMai);
		}
		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_ND_WASTE_VOLUME)) {
			writeCulminationValue("Decay, Waste", culminationValuesByType.get("CuVolumeLessDecayWastage"), includeMai);
		}
		if (context.getParams().containsOption(ExecutionOption.REPORT_INCLUDE_ND_WAST_BRKG_VOLUME)) {
			writeCulminationValue(
					"Decay, Waste, Breakage", culminationValuesByType.get("CuVolumeLessDecayWastageBreakage"),
					includeMai
			);
		}

	}

	private void writeCulminationValue(String label, CulminationValue value, boolean includeMai)
			throws YieldTableGenerationException {
		if (value == null) {
			return;
		}
		StringBuilder sb = new StringBuilder();
		sb.append(String.format("%26s: %9s: %6.1f %6s: %3d", label, "VOLUME", value.value, "AGE", value.age));
		if (includeMai) {
			sb.append(String.format(" %6s: %6.1f", "MAI", value.mai));
		}
		doWrite(sb.toString() + "\n");

	}

	@Override
	public void writePolygonTableTrailer(Integer yieldTableCount) throws YieldTableGenerationException {
	}

	@Override
	public void writeTrailer() throws YieldTableGenerationException {
		if (lastPolygonForTrailer == null)
			return;
		// Write all the required META DATA
		writeNotes();
		writeTableProperties();
		writeSpeciesParameters();
		writeSiteIndexCurvesUsed();
		writeAdditionalStandAttributes();
	}

	private void writeNotes() throws YieldTableGenerationException {
		doWrite("\n");

		if (context.getParams().containsOption(ExecutionOption.DO_INCLUDE_SPECIES_PROJECTION)) {
			doWrite("%s\n", "WARN: By Species values are only visible in the CSV version of the Yield Table");
		}
		for (String message : RunProcessingMessages.messages(context.getParams())) {
			doWrite("%s: %s\n", MessageSeverityCode.INFORMATION.getText(), message);
		}
		List<PolygonMessage> messages = lastPolygonForTrailer.getMessages();
		for (PolygonMessage message : messages) {
			doWrite("%s\n", message.getReportMessageText());
		}

		String stockableAreaNote = buildActualStockableAreaUsedNote(lastPolygonForTrailer);
		if (stockableAreaNote != null) {
			doWrite("%s\n", stockableAreaNote);
		}

		String defaultCCNote = buildDefaultCCNote(lastPolygonForTrailer);
		if (defaultCCNote != null) {
			doWrite("%s\n", defaultCCNote);
		}

		String yieldPredictedNote = buildYieldNotPredictedBeforeNote(lastPolygonForTrailer);
		if (yieldPredictedNote != null) {
			doWrite("%s\n", yieldPredictedNote);
		}

		doWrite("\n");
	}

	private String buildYieldNotPredictedBeforeNote(Polygon polygon) {
		Layer layer = polygon.getPrimaryLayer();
		if (layer.getFirstAgeWithYields() > 0) {
			return String.format("NOTE: Yields are not predicted prior to age %d", layer.getFirstAgeWithYields());
		} else if (layer.isAgeRequestedWithoutYields()) {
			return "NOTE: No yields produced. Sufficient height was not achieved.";
		}
		return null;
	}

	private String buildDefaultCCNote(Polygon polygon) {
		Layer layer = polygon.getPrimaryLayer();
		if (polygon.getInventoryStandard() == InventoryStandard.FIP
				&& (layer.getSuppliedCrownClosure() == null || layer.getSuppliedCrownClosure() <= 0)
				&& layer.getCrownClosure() != null && layer.getCrownClosure() > 0) {
			return String.format(
					"NOTE: Basal Area and Trees per HA computed using Default CC of %d%%", layer.getCrownClosure()
			);
		}
		return null;
	}

	/**
	 * @return the "NOTE: Actual Percent Stockable Area Used" line if the value was defaulted, or null if supplied.
	 */
	static String buildActualStockableAreaUsedNote(Polygon polygon) {
		Layer primaryLayer = polygon.getPrimaryLayer();
		Double suppliedPercentStockable = primaryLayer != null ? primaryLayer.getPercentStockable() : null;
		Double actualPercentStockable = polygon.getPercentStockable();

		if ( (suppliedPercentStockable == null || suppliedPercentStockable == 0.0) && actualPercentStockable != null) {
			return String.format("NOTE: Actual Percent Stockable Area Used : %.0f%%", actualPercentStockable);
		}
		return null;
	}

	/** Module versions shown in the table properties, read once from each module's build metadata. */
	static final class ModuleVersions {
		static final String EXTENDED_CORE = new VdypComponent(VdypComponent.moduleResourceName("vdyp-extended-core"))
				.getVersionNumber();
		static final String SI32 = new VdypComponent(VdypComponent.moduleResourceName("vdyp-si32")).getVersionNumber();

		private ModuleVersions() {
		}
	}

	private void writeTableProperties() throws YieldTableGenerationException {
		doWrite("\n");
		List<String> entries = new ArrayList<>();
		// The versions are the POM versions of the modules that replace the VDYP7 binaries: vdyp-extended-core for the
		// console and interface (UI and SRVR) and vdyp-si32 for the site index tools (SI).
		entries.add("VDYP UI Version Number... " + ModuleVersions.EXTENDED_CORE);
		entries.add("VDYP SRVR Version Number. " + ModuleVersions.EXTENDED_CORE);
		entries.add("VDYP SI Version Number... " + ModuleVersions.SI32);
		entries.add(String.format("SINDEX Version Number.... %3.2f", Sindxdll.VersionNumber() / 100f));

		if (lastPolygonForTrailer == null) {
			return;
		}
		Layer layer = lastPolygonForTrailer.getPrimaryLayer();
		if (layer == null) {
			return;
		}
		if (state == null) {
			return;
		}

		int speciesNum = 1;
		for (Species species : layer.getSp64sAsSupplied()) {
			entries.add(
					"Species " + speciesNum++ + "................ " + String.format("%-3s", species.getSpeciesCode())
							+ " (" + species.getSpeciesPercent() + "%)"
			);
		}

		GrowthModelCode growthModel = state.getGrowthModel(ProjectionTypeCode.PRIMARY);

		ProcessingModeCode processingMode = state.getProcessingMode(ProjectionTypeCode.PRIMARY);
		// set the defaults to actual start codes...
		if (processingMode == ProcessingModeCode.VRI_Default) {
			processingMode = ProcessingModeCode.VRI_VriStart;
		} else if (processingMode == ProcessingModeCode.FIP_Default) {
			processingMode = ProcessingModeCode.FIP_FipStart;
		}

		boolean isFIP = growthModel == GrowthModelCode.FIP;

		if (growthModel != GrowthModelCode.UNKNOWN) {
			entries.add(growthModel + " Calc Mode............ " + processingMode.value);
		}

		entries.add("BEC Zone................. " + lastPolygonForTrailer.getBecZone());
		String entry = "Incl Second Species Ht... ";
		if (isFIP) {
			entry += "N/A";
		} else if (context.getParams()
				.containsOption(ExecutionOption.DO_INCLUDE_SECONDARY_SPECIES_DOMINANT_HEIGHT_IN_YIELD_TABLE)) {
			entry += "Yes";
			List<Stand> stands = layer.getSp0sByPercent();
			if (stands != null && stands.size() > 1) {
				entry += " (" + stands.get(1).getSp0Code() + ")";
			}
		} else {
			entry += "No";
		}
		entries.add(entry);

		entry = "% Crown Closure Supplied. ";
		if (lastPolygonForTrailer.getInventoryStandard() == InventoryStandard.VRI) {
			entry += NOT_USED;
		} else if (lastPolygonForTrailer.getPrimaryLayer().getSuppliedCrownClosure() == null
				|| lastPolygonForTrailer.getPrimaryLayer().getSuppliedCrownClosure() < 0) {
			entry += "<None>";
		} else {
			entry += lastPolygonForTrailer.getPrimaryLayer().getSuppliedCrownClosure();
		}
		entries.add(entry);

		// Same as Crown Closure above: show <None> rather than null when no value was supplied
		Double suppliedPercentStockable = layer.getPercentStockable();
		entries.add(
				"% Stockable Area Supplied " + (suppliedPercentStockable == null || suppliedPercentStockable < 0
						? "<None>" : suppliedPercentStockable)
		);
		entries.add("CFS Eco Zone............. " + lastPolygonForTrailer.getCfsEcoZone());

		Species firstSpecies = layer.getSp64sByPercent() != null && !layer.getSp64sByPercent().isEmpty()
				? layer.getSp64sByPercent().get(0) : null;

		boolean gotAgeHeightSITriplet = firstSpecies != null && firstSpecies.getDominantHeight() != null
				&& firstSpecies.getDominantHeight() > 0 && firstSpecies.getTotalAge() != null
				&& firstSpecies.getTotalAge() > 0 && firstSpecies.getSiteIndex() != null
				&& firstSpecies.getSiteIndex() > 0;

		// don't show VRI parameters if the growth model is FIP
		boolean suppressVRIParamDisplay = growthModel == GrowthModelCode.FIP;
		// Two VRI modes also don't show the VRI parameters
		suppressVRIParamDisplay = suppressVRIParamDisplay && (processingMode == ProcessingModeCode.VRI_VriYoung
				|| processingMode == ProcessingModeCode.VRI_CrownClosure);
		// If you have an Age Triplet and the DOminant height is less than 10 then do not show the VRI parameters
		suppressVRIParamDisplay = suppressVRIParamDisplay && gotAgeHeightSITriplet
				&& firstSpecies.getDominantHeight() < 10;
		// If SI is supplied, then show BA/TPH as N/A in report, as they are on the form.
		suppressVRIParamDisplay = suppressVRIParamDisplay && !firstSpecies.getHaveComputedSiteIndex();
		suppressVRIParamDisplay = suppressVRIParamDisplay && layer.getBasalArea() == null;

		String tphEntry = "Trees Per Hectare........ ";
		String basalEntry = "Measured Basal Area...... ";
		if (suppressVRIParamDisplay) {
			tphEntry += NOT_USED;
			basalEntry += NOT_USED;
		} else {
			// BA and TPH are not supplied for Volume based input (e.g. FIP), so show them as not used rather than null
			tphEntry += layer.getTreesPerHectare() != null ? layer.getTreesPerHectare() : NOT_USED;
			basalEntry += layer.getBasalArea() != null ? layer.getBasalArea() : NOT_USED;
		}

		entries.add(tphEntry);
		entries.add(basalEntry);

		entries.add("Starting Total Age....... " + context.getParams().getAgeStart());
		entries.add("Finishing Total Age...... " + context.getParams().getAgeEnd());
		entries.add("Age Increment............ " + context.getParams().getAgeIncrement());

		boolean hasCfs = context.getParams().containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_CFS_BIOMASS);
		boolean hasVolume = context.getParams().containsOption(ExecutionOption.DO_INCLUDE_PROJECTED_MOF_VOLUMES);
		String projectedValuesLabel = (hasCfs && hasVolume) ? "Both" : hasCfs ? "CFS Biomass" : "Volume";
		entries.add("Projected Values......... " + projectedValuesLabel);

		for (Stand stand : layer.getSp0sAsSupplied()) {
			SP0Name speciesGroup = SP0Name.forText(stand.getSpeciesGroup().getSpeciesCode());
			entries.add(
					"Min DBH Limit: " + (String.format("%-3s", speciesGroup.getText()).replaceAll(" ", "."))
							+ "....... "
							+ (context.getParams().getUtils().get(speciesGroup).toString().replaceAll("\\+", "cm+"))
			);
		}
		doWrite("TABLE PROPERTIES...\n\n");
		int size = entries.size();
		// split point (second column starts here)
		int half = (size + 1) / 2;
		for (int i = 0; i < half; i++) {
			int j = i + half;
			if (j < entries.size()) {
				doWrite("%-40s %s\n", entries.get(i), entries.get(j));
			} else {
				doWrite("%-40s\n", entries.get(i));
			}
		}
		doWrite("\n");
	}

	private void writeSpeciesParameters() throws YieldTableGenerationException {
		doWrite("Species Parameters...\n");
		doWrite("Species |  %% Comp | Tot Age |  BH Age |  Height |    SI   |  YTBH   \n");
		doWrite("--------+---------+---------+---------+---------+---------+---------\n");
		Layer layer = lastPolygonForTrailer.getPrimaryLayer();
		List<Species> sp64s = layer.getSp64sAsSupplied();
		int size = sp64s.size();
		boolean isFIP = state.getGrowthModel(ProjectionTypeCode.PRIMARY) == GrowthModelCode.FIP;
		for (int index = 0; index < size; index++) {
			Species species = sp64s.get(index);
			String speciesCode = species.getSpeciesCode();
			Double percentComposition = species.getSpeciesPercent();

			// suppress age/ht info for secondary species when FIPSTart is used
			Double totalAge = isFIP && index > 0 ? null : species.getTotalAge();
			Double bhAge = isFIP && index > 0 ? null : species.getAgeAtBreastHeight();
			Double height = isFIP && index > 0 ? null : species.getDominantHeight();

			Double siteIndex = species.getSiteIndex();
			Double ytbH = species.getYearsToBreastHeight();

			doWrite("%-6s  |", speciesCode);
			doWrite("  %5.1f  |", percentComposition);

			if (totalAge == null) {
				doWrite("  %5s  |", "N/A");
			} else {
				doWrite("  %5.0f  |", totalAge);
			}
			if (bhAge == null) {
				doWrite("  %5s  |", "N/A");
			} else {
				doWrite("  %5.0f  |", bhAge);
			}
			if (height == null) {
				doWrite("  %5s  |", "N/A");
			} else {
				doWrite("  %5.2f  |", height);
			}
			if (siteIndex == null) {
				doWrite("  %5s  |", "N/A");
			} else {
				doWrite("  %5.2f  |", siteIndex);
			}
			if (ytbH == null) {
				doWrite("  %5s  ", "N/A");
			} else {
				doWrite("  %5.2f  ", ytbH);
			}
			doWrite("\n");
		}
		doWrite("\n");
	}

	class DominantSpeciesAges {
		int startingAge;
		int endingAge;
		String speciesCode;
	}

	private final Deque<DominantSpeciesAges> dominantSpeciesAges = new ArrayDeque<>();

	@Override
	public void recordDominantSpeciesByAge(int age, String dominantSpeciesCode) {
		DominantSpeciesAges lastItem = dominantSpeciesAges.peekLast();
		if (lastItem == null || !lastItem.speciesCode.equals(dominantSpeciesCode)) {
			if (lastItem != null) {
				lastItem.endingAge = age - 1;
			}
			DominantSpeciesAges newItem = new DominantSpeciesAges();
			newItem.startingAge = age;
			newItem.speciesCode = dominantSpeciesCode;
			dominantSpeciesAges.add(newItem);
		} else {
			lastItem.endingAge = age;
		}

	}

	protected record CulminationValue(int age, double mai, double value) {
	}

	@Override
	protected void recordCulminationValues(int age, EntityVolumeDetails entityVolumeDetails) {
		try {
			recordCulminationValue("WholeStemVolume", entityVolumeDetails.wholeStemVolume(), age);
			recordCulminationValue("CloseUtilizationVolume", entityVolumeDetails.closeUtilizationVolume(), age);
			recordCulminationValue("CuVolumeLessDecay", entityVolumeDetails.cuVolumeLessDecay(), age);
			recordCulminationValue("CuVolumeLessDecayWastage", entityVolumeDetails.cuVolumeLessDecayWastage(), age);
			recordCulminationValue(
					"CuVolumeLessDecayWastageBreakage", entityVolumeDetails.cuVolumeLessDecayWastageBreakage(), age
			);
		} catch (Exception e) {
			int a = 1;
		}
	}

	private void recordCulminationValue(String label, Double baseValue, int age) {
		if (baseValue != null && baseValue > 0) {
			double mai = baseValue / age;
			CulminationValue existing = culminationValuesByType.getOrDefault(label, null);
			if (existing == null || mai > existing.mai) {
				logger.info(
						"Recording culmination value for {}: age={}, mai={}, baseValue={}", label, age, mai, baseValue
				);
				culminationValuesByType.put(label, new CulminationValue(age, mai, baseValue));
			}
		}
	}

	private PolygonProjectionState state;

	@Override
	protected void recordPolygonProjectionState(PolygonProjectionState state) {
		this.state = state;
	}

	private void writeSiteIndexCurvesUsed() throws YieldTableGenerationException {
		doWrite("Site Index Curves Used...\n");

		doWrite("  Age Range | Species | SI Curve Name                                     \n");
		doWrite(" -----------+---------+-------------------------------------------------\n");

		for (DominantSpeciesAges dominantSpeciesAge : dominantSpeciesAges) {
			doWrite("%10s  |", dominantSpeciesAge.startingAge + "-" + dominantSpeciesAge.endingAge);
			SiteIndexEquation siCurve = SiteTool
					.getSICurve(dominantSpeciesAge.speciesCode, lastPolygonForTrailer.getIsCoastal());
			doWrite("%7s  |", SiteTool.getSiteCurveSINDEXSpecies(siCurve));
			doWrite(" %s\n", siCurve + " - " + SiteTool.getSICurveName(siCurve));
		}

		doWrite("\n");
	}

	private void writeAdditionalStandAttributes() throws YieldTableGenerationException {
		// This is where adjust details are written, but none are currently applied
		doWrite("Additional Stand Attributes:\n");
		doWrite("----------------------------\n\n");
		doWrite("        None Applied.");
	}

	private void doWrite(String message, Object... args) throws YieldTableGenerationException {

		try {
			outputStream.write(String.format(message, args).getBytes());
		} catch (IOException e) {
			throw toYieldTableGenerationException(lastPolygonForTrailer, e);
		}
	}

	static YieldTableGenerationException toYieldTableGenerationException(Polygon lastPolygonForTrailer, IOException e) {
		if (lastPolygonForTrailer != null) {
			return new YieldTableGenerationException(lastPolygonForTrailer.getFeatureId(), e);
		}
		return new YieldTableGenerationException(e);
	}

	@Override
	public final void close() {
		Utils.close(outputStream, "TextYieldTableWriter.outputStream");
		outputStream = null;
	}
}
