package ca.bc.gov.nrs.vdyp.batch.service;

import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.JobParameters;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import ca.bc.gov.nrs.vdyp.batch.exception.BatchResultAggregationException;
import ca.bc.gov.nrs.vdyp.batch.model.VDYPProjectionProgressUpdate;
import ca.bc.gov.nrs.vdyp.batch.util.BatchConstants;
import ca.bc.gov.nrs.vdyp.batch.util.BatchUtils;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.ProjectionRequestValidationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.projection.AlertCounts;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionRequestParametersValidator;
import ca.bc.gov.nrs.vdyp.ecore.projection.RunProcessingMessages;

/**
 * Service responsible for aggregating VDYP projection results from all partitions into a single consolidated output ZIP
 * file.
 */
@Service
public class BatchResultAggregationService {

	private static final Logger logger = LoggerFactory.getLogger(BatchResultAggregationService.class);

	/** Size of the buffer between the ZIP writer and the output file. */
	private static final int ZIP_OUTPUT_BUFFER_SIZE = 64 * 1024;

	/** Size of the character buffer used when writing merged CSV lines into a ZIP entry. */
	private static final int ZIP_ENTRY_WRITER_BUFFER_SIZE = 64 * 1024;

	private static final String LINE_SEPARATOR = System.lineSeparator();

	private final ObjectMapper objectMapper;

	public BatchResultAggregationService(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Value("${batch.partition.min-valid-file-size}")
	private int minValidFileSize;

	/**
	 * Aggregates all partition results into a single consolidated ZIP file within the job directory.
	 *
	 * @return Path to the consolidated ZIP file
	 */
	public Path aggregateResultsFromJobDir(
			@NonNull Long jobExecutionId, @NonNull String jobGuid, @NonNull String jobBaseDir,
			@NonNull String jobTimestamp, @NonNull VDYPProjectionProgressUpdate finalProgress,
			@NonNull Duration duration, @NonNull JobParameters jobParameters
	) throws BatchResultAggregationException {
		logger.info(
				"[GUID: {}] Starting result aggregation for job execution: {} from job directory: {}", jobGuid,
				jobExecutionId, jobBaseDir
		);

		try {
			Path jobBasePath = Paths.get(jobBaseDir);
			BatchUtils.confirmDirectoryExists(jobBasePath);

			logger.debug("Using job base directory: {}", jobBasePath);

			// Collect all partition output directories from job-specific directory
			List<Path> partitionOutputDirs = findPartitionOutputDirectories(jobBasePath);
			logger.debug("Found {} partition output directories to aggregate", partitionOutputDirs.size());

			// Create final ZIP file
			Path finalZipPath = BatchUtils.getFinalZipName(jobBasePath, jobTimestamp);

			if (partitionOutputDirs.isEmpty()) {
				logger.warn("No partition output directories found for aggregation");
				return createEmptyResultZip(finalZipPath, jobParameters);
			}

			// Aggregate results
			try (ZipOutputStream zipOut = newBufferedZipOutputStream(finalZipPath)) {
				aggregateYieldTables(partitionOutputDirs, zipOut);
				aggregateLogs(partitionOutputDirs, zipOut, jobParameters);
				writeTotalProgress(zipOut, finalProgress, duration);
				writeParameters(zipOut, jobParameters);
				logger.info("Successfully created consolidated ZIP file: {}", finalZipPath);
			}

			return finalZipPath;

		} catch (IOException | ProjectionRequestValidationException e) {
			throw BatchResultAggregationException
					.handleResultAggregationFailure(e, "Failed to aggregate results", jobGuid, jobExecutionId, logger);
		}
	}

	/**
	 * Finds all partition output directories in the job base directory.
	 */
	private List<Path> findPartitionOutputDirectories(Path jobBasePath) throws IOException {
		List<Path> partitionDirs = new ArrayList<>();

		logger.debug("Searching for partition output directories in: {}", jobBasePath);

		// List all items in base directory for debugging
		try (Stream<Path> allItems = Files.list(jobBasePath)) {
			allItems.forEach(
					item -> logger
							.trace("Found item: {} (isDirectory: {})", item.getFileName(), Files.isDirectory(item))
			);
		}

		try (Stream<Path> files = Files.list(jobBasePath)) {
			files.filter(Files::isDirectory).filter(dir -> {
				String dirName = dir.getFileName().toString();
				boolean matches = dirName.startsWith(BatchConstants.Partition.OUTPUT_FOLDER_NAME_PREFIX)
						|| dirName.matches(BatchConstants.Partition.OUTPUT_FOLDER_NAME_PREFIX + "\\d+");
				logger.trace("Directory {} matches output partition pattern: {}", dirName, matches);
				return matches;
			}).forEach(partitionDirs::add);
		}

		logger.debug(
				"Found {} partition directories: {}", partitionDirs.size(),
				partitionDirs.stream().map(p -> p.getFileName().toString()).toList()
		);

		// Sort partition directories by partition number (NOT alphabetically by name).
		// This is critical for TABLE_NUM assignment in yield tables,
		// as TABLE_NUM is assigned sequentially based on the order in which
		// polygon/layer combinations are encountered during partition aggregation.
		//
		// IMPORTANT: Must sort by numeric partition number, not string comparison:
		// - Correct: partition0, partition1, partition2, ..., partition10, partition11
		// - Wrong: partition0, partition1, partition10, partition11, partition2, ... (alphabetical)
		partitionDirs.sort(Comparator.comparingInt(this::extractPartitionNumber));

		logger.trace(
				"Sorted partition directories by number: {}",
				partitionDirs.stream().map(p -> String.format("%s(%d)", p.getFileName(), extractPartitionNumber(p)))
						.toList()
		);

		return partitionDirs;
	}

	/**
	 * Extracts the partition number from a partition directory path.
	 *
	 * Examples: - "output-partition0" -> 0 - "output-partition11" -> 11 - "input-partition5" -> 5
	 *
	 * @param partitionPath Path to partition directory
	 * @return Partition number, or Integer.MAX_VALUE if extraction fails (will sort to end)
	 */
	private int extractPartitionNumber(Path partitionPath) {
		String dirName = partitionPath.getFileName().toString();

		// Remove "output-partition" or "input-partition" prefix
		String numberPart = dirName.replace(BatchConstants.Partition.OUTPUT_FOLDER_NAME_PREFIX, "")
				.replace(BatchConstants.Partition.INPUT_FOLDER_NAME_PREFIX, "");

		try {
			return Integer.parseInt(numberPart);
		} catch (NumberFormatException e) {
			logger.warn("Failed to extract partition number from directory name: {}", dirName);
			return Integer.MAX_VALUE; // Sort invalid partitions to end
		}
	}

	/**
	 * Aggregates yield tables from all partitions, merging tables of the same type.
	 *
	 * Ensures correct data ordering by: 1. Processing partitions in ascending order (partition0, partition1, ...) 2.
	 * Within each partition, processing files in chronological order based on filename timestamp
	 *
	 * This preserves the original input file order since: - Input files are sorted by FEATURE_ID - Partitioning
	 * maintains FEATURE_ID order across partitions - Each partition processes its data in order - Aggregation
	 * reconstructs the original sequence
	 *
	 * @throws IOException if aggregation fails
	 */
	private void aggregateYieldTables(List<Path> partitionOutputDirs, ZipOutputStream zipOut) throws IOException {
		logger.debug("Aggregating yield tables from {} partitions", partitionOutputDirs.size());

		Map<String, List<Path>> allYieldTablePaths = new HashMap<>();

		// Collect all yield tables from partitions (already sorted by partition number)
		// CRITICAL: Process partitions in order and collect files sequentially to maintain order
		for (Path partitionOutputDir : partitionOutputDirs) {
			Map<String, List<Path>> partitionYieldTables = collectYieldTablesFromPartition(partitionOutputDir);

			// Sort files within this partition by filename (contains timestamp)
			// Example: YieldTables_batch-1-partition0-projection-HCSV-2025_12_08_21_35_00_3599_YieldTable.csv
			for (Map.Entry<String, List<Path>> entry : partitionYieldTables.entrySet()) {
				entry.getValue().sort(Comparator.comparing(path -> path.getFileName().toString()));
				// Add files from this partition in order - DO NOT sort the final list
				allYieldTablePaths.computeIfAbsent(entry.getKey(), k -> new ArrayList<>()).addAll(entry.getValue());
			}

			logger.trace(
					"Added {} yield table files from partition {} (total so far: {})", partitionYieldTables.size(),
					partitionOutputDir.getFileName(), allYieldTablePaths.size()
			);
		}

		if (allYieldTablePaths.isEmpty()) {
			logger.warn("No yield tables found in any partition directory");
			return;
		}

		logger.debug(
				"Collected {} yield table files in correct order: ppartition0 through partitionN sequentially",
				allYieldTablePaths.size()
		);

		// Merge all yield tables in the correct order (DO NOT re-sort here)
		for (Map.Entry<String, List<Path>> entry : allYieldTablePaths.entrySet()) {
			mergeYieldTables(entry.getValue(), zipOut, partitionOutputDirs, entry.getKey());
		}

		logger.debug("Aggregated {} yield table files in order", allYieldTablePaths.size());
	}

	/**
	 * Collects yield table files from a partition output directory.
	 *
	 * @return List of yield table file paths from this partition
	 * @throws IOException if directory walking fails
	 */
	private Map<String, List<Path>> collectYieldTablesFromPartition(Path partitionOutputDir) throws IOException {
		Map<String, List<Path>> yieldTables = new HashMap<>();

		if (!isValidPartitionDirectory(partitionOutputDir)) {
			return yieldTables;
		}

		try (Stream<Path> files = Files.walk(partitionOutputDir)) {
			files.filter(Files::isRegularFile).filter(file -> isYieldTableFile(file.getFileName().toString()))
					.forEach(t -> {
						String fileName = t.getFileName().toString();
						int periodIndex = fileName.lastIndexOf(".");
						String fileType = fileName.substring(periodIndex + 1).toLowerCase();
						yieldTables.computeIfAbsent(fileType, k -> new ArrayList<>()).add(t);
						logger.trace(
								"Found yield table file: {} in partition {}", fileName, partitionOutputDir.getFileName()
						);
					});
		}

		return yieldTables;
	}

	/**
	 * Determines if a file is a yield table based on its name.
	 */
	private boolean isYieldTableFile(String fileName) {
		String lowerName = fileName.toLowerCase();
		return (lowerName.contains("yield")) && !isLogFile(fileName);
	}

	/**
	 * Merges multiple yield tables of the same type into a single file in the ZIP. For CSV files, assigns TABLE_NUM
	 * based on polygon/layer combinations. Other report formats are copied unchanged.
	 *
	 * @throws IOException if merging fails
	 */
	private void mergeYieldTables(
			List<Path> tablePaths, ZipOutputStream zipOut, List<Path> partitionOutputDirs, String fileType
	) throws IOException {
		ZipEntry zipEntry = new ZipEntry(BatchConstants.File.YIELD_TABLE_TYPE + "." + fileType);
		zipOut.putNextEntry(zipEntry);

		if (!"csv".equals(fileType)) {
			// Text reports contain commas too; CSV numbering would overwrite their first species.
			for (Path tablePath : tablePaths) {
				Files.copy(tablePath, zipOut);
			}
			zipOut.closeEntry();
			return;
		}

		TableNumberAssigner tableNumberAssigner = new TableNumberAssigner();
		boolean isFirstFile = true;
		boolean headerWritten = false;

		// Buffered UTF-8 writer for this entry, so that lines are encoded and handed to the ZIP stream in large blocks
		// rather than one String concatenation and getBytes call per line. It is flushed, not closed, before the
		// entry is closed, because closing it would close the ZIP stream.
		Writer entryWriter = new BufferedWriter(
				new OutputStreamWriter(zipOut, StandardCharsets.UTF_8), ZIP_ENTRY_WRITER_BUFFER_SIZE
		);

		for (Path tablePath : tablePaths) {
			ProcessYieldTableResult result = processYieldTableFile(
					tablePath, entryWriter, tableNumberAssigner, isFirstFile
			);

			// Update isFirstFile status for next iteration
			// (if current file had content, next file is no longer first)
			isFirstFile = result.isFirstFile();

			// Track if a header was written
			if (result.getHeader() != null) {
				headerWritten = true;
			}
		}

		// If no header was written, try to find and write one from partition directories
		logger.debug("Header written status: {}", headerWritten);
		if (!headerWritten) {
			// No header written during processing - try to recover header from partition files
			logger.trace("No header was written during processing. Attempting header recovery from partitions.");
			String recoveredHeader = searchForValidHeaderInPartitions(partitionOutputDirs);
			if (recoveredHeader != null) {
				logger.trace("Recovered header from partition directories and writing to YieldTable.csv");
				writeLineToZip(recoveredHeader, entryWriter);
			} else {
				logger.warn("No valid header found in any partition directory. YieldTable.csv will have no header.");
			}
		}

		entryWriter.flush();
		zipOut.closeEntry();

		logger.debug(
				"Merged {} files into yield table: {} with {} unique polygon/layer combinations", tablePaths.size(),
				BatchConstants.File.YIELD_TABLE_FILENAME, tableNumberAssigner.getUniqueCount()
		);
	}

	/**
	 * Processes a single yield table file and writes its content to the ZIP entry writer.
	 *
	 * @throws IOException if file reading fails
	 */
	private ProcessYieldTableResult processYieldTableFile(
			Path tablePath, Writer entryWriter, TableNumberAssigner tableNumberAssigner, boolean isFirstFile
	) throws IOException {
		if (!Files.exists(tablePath)) {
			logger.warn("Yield table file does not exist: {}", tablePath);
			return new ProcessYieldTableResult(isFirstFile, null);
		}

		if (!Files.isReadable(tablePath)) {
			logger.warn("Yield table file is not readable: {}", tablePath);
			return new ProcessYieldTableResult(isFirstFile, null);
		}

		String capturedHeader = null;
		boolean updatedIsFirstFile = isFirstFile;

		try (Stream<String> lines = Files.lines(tablePath, StandardCharsets.UTF_8)) {
			Iterator<String> lineIterator = lines.iterator();

			if (lineIterator.hasNext()) {
				ProcessFirstLineResult firstLineResult = processFirstLine(
						lineIterator.next(), entryWriter, tableNumberAssigner, isFirstFile
				);
				capturedHeader = firstLineResult.getHeader();
				updatedIsFirstFile = firstLineResult.isFirstFile();
			}

			processRemainingLines(lineIterator, entryWriter, tableNumberAssigner);
		}

		// Return updated isFirstFile status (false only if we actually processed content)
		return new ProcessYieldTableResult(updatedIsFirstFile, capturedHeader);
	}

	/**
	 * Processes the first line of a yield table file (header or data line).
	 */
	private ProcessFirstLineResult processFirstLine(
			String firstLine, Writer entryWriter, TableNumberAssigner tableNumberAssigner, boolean isFirstFile
	) throws IOException {
		if (BatchUtils.isHeaderLine(firstLine)) {
			if (isFirstFile) {
				writeLineToZip(firstLine, entryWriter);
			}
			return new ProcessFirstLineResult(false, firstLine); // Header processed, return it
		} else {
			// Not a header, this is a data line - process it
			processDataLine(firstLine, entryWriter, tableNumberAssigner);
			return new ProcessFirstLineResult(isFirstFile, null); // Keep first file status for data-only files
		}
	}

	/**
	 * Processes the remaining data lines from a yield table file.
	 */
	private void processRemainingLines(
			Iterator<String> lineIterator, Writer entryWriter, TableNumberAssigner tableNumberAssigner
	) throws IOException {
		while (lineIterator.hasNext()) {
			processDataLine(lineIterator.next(), entryWriter, tableNumberAssigner);
		}
	}

	/**
	 * Processes a single data line and writes it to the ZIP entry writer.
	 */
	private void processDataLine(String line, Writer entryWriter, TableNumberAssigner tableNumberAssigner)
			throws IOException {
		String processedLine = tableNumberAssigner.assignTableNumber(line);
		if (processedLine != null) {
			writeLineToZip(processedLine, entryWriter);
		}
	}

	/**
	 * Writes a line, followed by the platform line separator, to the buffered writer for the current ZIP entry.
	 */
	private void writeLineToZip(String line, Writer entryWriter) throws IOException {
		entryWriter.write(line);
		entryWriter.write(LINE_SEPARATOR);
	}

	/**
	 * Searches partition directories for a valid yield table header. Returns immediately when first valid header is
	 * found.
	 *
	 * @param partitionOutputDirs List of partition output directories to search
	 * @return The first valid header found, or null if no valid header exists in any partition directory. Callers MUST
	 *         check for null before using the returned value.
	 */
	private String searchForValidHeaderInPartitions(List<Path> partitionOutputDirs) {
		logger.debug("Searching for valid header with min file size: {} bytes", minValidFileSize);

		for (Path partitionDir : partitionOutputDirs) {
			if (!isValidPartitionDirectory(partitionDir)) {
				continue;
			}

			try (Stream<Path> files = Files.walk(partitionDir)) {
				// Find first file that meets all criteria and has a valid header
				String header = files.filter(Files::isRegularFile)
						.filter(file -> isYieldTableFile(file.getFileName().toString())).filter(file -> {
							try {
								return Files.size(file) >= minValidFileSize;
							} catch (IOException e) {
								logger.warn("Failed to get size of file: {}", file, e);
								return false;
							}
						}).map(file -> {
							String extractedHeader = extractHeaderFromFile(file);
							if (extractedHeader != null) {
								logger.trace("Found valid header in file: {}", file.getFileName());
							}
							return extractedHeader;
						}).filter(h -> h != null).findFirst().orElse(null);

				if (header != null) {
					return header;
				}
			} catch (IOException e) {
				logger.warn("Error searching partition directory for header: {}", partitionDir, e);
			}
		}

		return null;
	}

	/**
	 * Extracts header from a yield table file if it exists and is valid.
	 *
	 * @param filePath Path to the yield table file
	 * @return The header line if found and valid, or null if the file cannot be read or contains no valid header.
	 *         Callers MUST check for null before using the returned value.
	 */
	private String extractHeaderFromFile(Path filePath) {
		try (Stream<String> lines = Files.lines(filePath, StandardCharsets.UTF_8)) {
			String firstLine = lines.findFirst().orElse(null);
			if (firstLine != null && BatchUtils.isHeaderLine(firstLine)) {
				return firstLine;
			}
		} catch (IOException e) {
			logger.error("Failed to read file for header extraction: {}", filePath, e);
		}
		return null;
	}

	/**
	 * Result of processing a yield table file.
	 */
	private static class ProcessYieldTableResult {
		private final boolean isFirstFile;
		private final String header;

		public ProcessYieldTableResult(boolean isFirstFile, String header) {
			this.isFirstFile = isFirstFile;
			this.header = header;
		}

		public boolean isFirstFile() {
			return isFirstFile;
		}

		public String getHeader() {
			return header;
		}
	}

	/**
	 * Result of processing the first line of a yield table file.
	 */
	private static class ProcessFirstLineResult {
		private final boolean isFirstFile;
		private final String header;

		public ProcessFirstLineResult(boolean isFirstFile, String header) {
			this.isFirstFile = isFirstFile;
			this.header = header;
		}

		public boolean isFirstFile() {
			return isFirstFile;
		}

		public String getHeader() {
			return header;
		}
	}

	private class TableNumberAssigner {
		private int tableNum = 0;
		private String lastTableNum = "";
		private String lastFeatureNum = "";

		/**
		 * Assigns TABLE_NUM based on polygon/layer combination.
		 *
		 * @param line The CSV line to process
		 * @return The processed line with correct TABLE_NUM, or null if line should be skipped (e.g., empty line, or
		 *         missing FEATURE_ID). Callers MUST check for null before using the returned value.
		 */
		public String assignTableNumber(String line) {
			if (line == null || line.trim().isEmpty()) {
				return line;
			}

			// Fast path: Extract only the columns we need using indexOf()
			// CSV structure: "TABLE_NUM","FEATURE_ID","DISTRICT","MAP_ID","POLYGON_ID","LAYER_ID",...
			int firstComma = line.indexOf(',');
			if (firstComma == -1) {
				return line; // No commas, return as-is
			}

			int secondComma = line.indexOf(',', firstComma + 1);
			if (secondComma == -1) {
				return line; // Not enough columns
			}

			// Extract FEATURE_ID (column 1) - between first and second comma
			String tableNumStr = line.substring(0, firstComma).trim();
			// Extract FEATURE_ID (column 1) - between first and second comma
			String featureId = line.substring(firstComma + 1, secondComma).trim();

			if (tableNumStr.isEmpty()) {
				// No FEATURE_ID, skip this line
				logger.warn("Skipping line with missing TABLE_NUM: {}", line);
				return null;
			}
			if (featureId.isEmpty()) {
				// No FEATURE_ID, skip this line
				logger.warn("Skipping line with missing FEATURE_ID: {}", line);
				return null;
			}

			if (!lastFeatureNum.equals(featureId) || !lastTableNum.equals(tableNumStr)) {
				tableNum++;
				lastFeatureNum = featureId;
				lastTableNum = tableNumStr;
			}

			return tableNum + line.substring(firstComma);
		}

		/**
		 * Gets the number of unique polygon/layer combinations processed.
		 */
		public int getUniqueCount() {
			return tableNum;
		}
	}

	/**
	 * Validates if a partition directory is valid for processing.
	 */
	private boolean isValidPartitionDirectory(Path partitionDir) {
		if (partitionDir == null || !Files.exists(partitionDir)) {
			logger.warn("Partition directory does not exist or is null: {}", partitionDir);
			return false;
		}

		if (!Files.isDirectory(partitionDir)) {
			logger.warn("Partition path is not a directory: {}", partitionDir);
			return false;
		}

		return true;
	}

	/**
	 * Aggregates log files from all partitions.
	 *
	 * Ensures correct data ordering by: 1. Processing partitions in ascending order (partition0, partition1, ...) 2.
	 * Within each partition, processing files in chronological order based on filename timestamp
	 *
	 * This maintains consistency with yield table aggregation and preserves the original processing sequence from the
	 * input files.
	 *
	 * @throws IOException if aggregation fails
	 */
	private void aggregateLogs(List<Path> partitionDirs, ZipOutputStream zipOut, JobParameters jobParameters)
			throws IOException, ProjectionRequestValidationException {
		logger.debug("Aggregating log files from {} partitions", partitionDirs.size());

		Map<String, List<Path>> logsByType = new HashMap<>();

		// Collect log files from each partition (already sorted by partition number)
		// CRITICAL: Process partitions in order and maintain sequence to preserve original data order
		for (Path partitionDir : partitionDirs) {
			if (isValidPartitionDirectory(partitionDir)) {
				List<Path> partitionLogs = collectLogFilesFromPartition(partitionDir);

				// Sort files within this partition by filename (contains timestamp)
				partitionLogs.sort(Comparator.comparing(path -> path.getFileName().toString()));

				// Group by log type while maintaining partition order
				for (Path logPath : partitionLogs) {
					String logType = extractLogType(logPath.getFileName().toString());
					logsByType.computeIfAbsent(logType, k -> new ArrayList<>()).add(logPath);
				}

				logger.trace(
						"Added {} log files from partition {} (grouped by type)", partitionLogs.size(),
						partitionDir.getFileName()
				);
			}
		}

		logger.debug(
				"Collected log files in correct order: partition0 through partitionN sequentially (grouped by {} types)",
				logsByType.size()
		);

		// Merge and add to ZIP (files are already in correct order: partition order + timestamp order)
		// DO NOT re-sort here - order is already correct from partition iteration
		for (Map.Entry<String, List<Path>> entry : logsByType.entrySet()) {
			String logType = entry.getKey();
			List<Path> logPaths = entry.getValue();

			if (!logPaths.isEmpty()) {
				mergeLogs(logType, logPaths, zipOut, jobParameters);
			}
		}

		logger.debug("Aggregated {} different types of log files in order", logsByType.size());
	}

	/**
	 * Collects log files from a single partition directory.
	 *
	 * @return List of log file paths from this partition
	 * @throws IOException if directory walking fails
	 */
	private List<Path> collectLogFilesFromPartition(Path partitionDir) throws IOException {
		List<Path> logFiles = new ArrayList<>();

		try (Stream<Path> files = Files.walk(partitionDir)) {
			files.filter(Files::isRegularFile).filter(file -> isLogFile(file.getFileName().toString()))
					.forEach(logFiles::add);
		}

		return logFiles;
	}

	/**
	 * Determines if a file is a log file.
	 */
	private boolean isLogFile(String fileName) {
		String lowerName = fileName.toLowerCase();
		return (lowerName.contains("log") || lowerName.contains("error") || lowerName.contains("debug"))
				&& !lowerName.contains("progress"); // skip progress logs
	}

	/**
	 * Extracts the log type from the filename.
	 */
	private String extractLogType(String fileName) {
		String lowerName = fileName.toLowerCase();
		if (lowerName.contains("error")) {
			return BatchConstants.File.LOG_TYPE_ERROR;
		}
		if (lowerName.contains("progress")) {
			return BatchConstants.File.LOG_TYPE_PROGRESS;
		}
		if (lowerName.contains("debug")) {
			return BatchConstants.File.LOG_TYPE_DEBUG;
		}

		return "General";
	}

	/**
	 * Merges multiple log files of the same type into a single file in the ZIP.
	 */
	private void mergeLogs(String logType, List<Path> logPaths, ZipOutputStream zipOut, JobParameters jobParameters)
			throws IOException, ProjectionRequestValidationException {
		String mergedLogFileName = String.format("%sLog.txt", logType);

		ZipEntry zipEntry = new ZipEntry(mergedLogFileName);
		zipOut.putNextEntry(zipEntry);

		if (BatchConstants.File.LOG_TYPE_ERROR.equals(logType)) {
			Parameters parameters = objectMapper
					.readValue(jobParameters.getString(BatchConstants.Projection.PARAMETERS_JSON), Parameters.class);
			var validatedParameters = ProjectionRequestParametersValidator
					.validate(parameters, ProjectionRequestKind.HCSV);
			if (validatedParameters.containsOption(Parameters.ExecutionOption.DO_ENABLE_ERROR_LOGGING)) {
				zipOut.write(RunProcessingMessages.create(validatedParameters).getBytes(StandardCharsets.UTF_8));
			}
		}

		int totalFiles = logPaths.size();
		int failedFiles = 0;

		for (Path logPath : logPaths) {
			try {
				Files.copy(logPath, zipOut);
				if (!BatchConstants.File.LOG_TYPE_ERROR.equals(logType))
					zipOut.write("\n".getBytes(StandardCharsets.UTF_8));
			} catch (IOException e) {
				failedFiles++;
				logger.warn("Failed to copy log file to ZIP: {} (error: {})", logPath, e.getMessage());
			}
		}

		zipOut.closeEntry();

		int successFiles = totalFiles - failedFiles;
		if (failedFiles > 0) {
			logger.warn(
					"Merged {} log files into: {} (success: {}, failed: {})", totalFiles, mergedLogFileName,
					successFiles, failedFiles
			);
		} else {
			logger.debug("Merged {} log files into: {}", totalFiles, mergedLogFileName);
		}
	}

	private void
			writeTotalProgress(ZipOutputStream zipOut, VDYPProjectionProgressUpdate progressUpdate, Duration duration)
					throws IOException {
		String mergedLogFileName = String.format("%sLog.txt", "Progress");

		ZipEntry zipEntry = new ZipEntry(mergedLogFileName);
		zipOut.putNextEntry(zipEntry);

		int total = progressUpdate.polygonsProcessed() + progressUpdate.polygonsSkipped();
		int failedToProject = failedToProjectCount(progressUpdate, total);
		String progress = String.format(
				"""
						Projection Type: HCSV
						Processed %s polygons...
						Processing summary: %s polygons Projected Successfully + %s Failed to Project = %s Processed
						%sTotal Duration: %s""", withCommas(total), withCommas(total - failedToProject),
				withCommas(failedToProject), withCommas(total), alertsSummary(progressUpdate),
				BatchUtils.formatDuration(duration)
		);
		zipOut.write(progress.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Number of polygons that failed to project: the polygons with at least one Error alert, capped at the total so the
	 * summary adds up. This matches the Polygons Processed tooltip in the UI. When the update has no alert counts, the
	 * skipped polygon count is the only failure count available, so it is used as the fallback.
	 */
	private static int failedToProjectCount(VDYPProjectionProgressUpdate progressUpdate, int total) {
		AlertCounts alertCounts = progressUpdate.alertCounts();
		if (alertCounts == null) {
			return progressUpdate.polygonsSkipped();
		}
		return Math.min(total, Math.max(0, alertCounts.errorPolygonCount()));
	}

	// Empty when the update has no alert counts
	private static String alertsSummary(VDYPProjectionProgressUpdate progressUpdate) {
		AlertCounts alertCounts = progressUpdate.alertCounts();
		if (alertCounts == null) {
			return "";
		}
		String totalAlerts = withCommas(progressUpdate.projectionErrors());
		return String.format(
				"""
						Generated %s Alerts ...
						Alerts summary: %s Errors (%s) + %s Warnings (%s) + %s Info Messages (%s) = %s Alerts
						""", totalAlerts, withCommas(alertCounts.errorMessageCount()),
				polygons(alertCounts.errorPolygonCount()), withCommas(alertCounts.warningMessageCount()),
				polygons(alertCounts.warningPolygonCount()), withCommas(alertCounts.infoMessageCount()),
				polygons(alertCounts.infoPolygonCount()), totalAlerts
		);
	}

	// e.g. 4092 -> "4,092"
	private static String withCommas(int value) {
		return String.format(Locale.US, "%,d", value);
	}

	// e.g. 1 -> "1 Polygon", 1500 -> "1,500 Polygons"
	private static String polygons(int count) {
		return withCommas(count) + (count == 1 ? " Polygon" : " Polygons");
	}

	/**
	 * Writes the projection request parameters JSON, as received with the job, to the ZIP as
	 * {@link Parameters#JSON_FILE_NAME}. Nothing is written if the job has no parameters.
	 */
	private void writeParameters(ZipOutputStream zipOut, JobParameters jobParameters) throws IOException {
		String parametersJson = jobParameters.getString(BatchConstants.Projection.PARAMETERS_JSON);
		if (parametersJson == null || parametersJson.isBlank()) {
			logger.warn("Job has no projection parameters; {} not written", Parameters.JSON_FILE_NAME);
			return;
		}
		Parameters parameters = objectMapper.readValue(parametersJson, Parameters.class);
		zipOut.putNextEntry(new ZipEntry(Parameters.JSON_FILE_NAME));
		zipOut.write(
				objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(parameters)
						.getBytes(StandardCharsets.UTF_8)
		);
		zipOut.closeEntry();
	}

	/**
	 * Opens a ZIP writer on the given path with a buffered output stream underneath, so that the many small writes
	 * produced while aggregating are written to disk in large blocks.
	 */
	private static ZipOutputStream newBufferedZipOutputStream(Path zipPath) throws IOException {
		return new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zipPath), ZIP_OUTPUT_BUFFER_SIZE));
	}

	/**
	 * Creates an empty result ZIP file when no results are found.
	 */
	private Path createEmptyResultZip(Path zipPath, JobParameters jobParameters) throws IOException {
		try (ZipOutputStream zipOut = newBufferedZipOutputStream(zipPath)) {
			writeParameters(zipOut, jobParameters);

			ZipEntry readmeEntry = new ZipEntry("README.txt");
			zipOut.putNextEntry(readmeEntry);

			String readme = """
					VDYP Batch Processing Results
					No results were generated from this batch job.
					This may indicate that no polygons were successfully processed.
					""";
			zipOut.write(readme.getBytes(StandardCharsets.UTF_8));
			zipOut.closeEntry();
		}

		logger.debug("Created empty result ZIP: {}", zipPath);
		return zipPath;
	}

	/**
	 * Deletes all input-partition directories under the job base directory. Runs as the first step of result
	 * aggregation, since input partitions are no longer needed once the worker steps have finished processing them,
	 * well before the output ZIP has been assembled or validated.
	 */
	public void cleanupInputPartitionDirectories(Path jobBasePath) {
		cleanupPartitionDirectoriesWithPrefix(jobBasePath, BatchConstants.Partition.INPUT_FOLDER_NAME_PREFIX);
	}

	/**
	 * Deletes all output-partition directories under the job base directory. Must only be called after the consolidated
	 * ZIP has been created (and ideally validated), since aggregation reads results from these directories.
	 */
	public void cleanupOutputPartitionDirectories(Path jobBasePath) {
		cleanupPartitionDirectoriesWithPrefix(jobBasePath, BatchConstants.Partition.OUTPUT_FOLDER_NAME_PREFIX);
	}

	/**
	 * Finds and recursively deletes all directories directly under the job base directory whose name starts with the
	 * given prefix.
	 */
	private void cleanupPartitionDirectoriesWithPrefix(Path jobBasePath, String prefix) {
		logger.debug("Starting cleanup of '{}' partition directories in: {}", prefix, jobBasePath);

		if (!Files.exists(jobBasePath) || !Files.isDirectory(jobBasePath)) {
			logger.warn("Job base directory does not exist or is not a directory: {}", jobBasePath);
			return;
		}

		int deletedDirs = 0;

		try (Stream<Path> files = Files.list(jobBasePath)) {
			List<Path> partitionDirs = files.filter(Files::isDirectory)
					.filter(dir -> dir.getFileName().toString().startsWith(prefix)).toList();

			for (Path partitionDir : partitionDirs) {
				if (deletePartitionDirectory(partitionDir)) {
					deletedDirs++;
				}
			}
		} catch (IOException e) {
			logger.error("Failed to list partition directories for cleanup: {}", jobBasePath, e);
		}

		logger.debug("Cleanup completed. Deleted {} '{}' partition directories", deletedDirs, prefix);
	}

	/**
	 * Deletes a single partition directory and its contents.
	 *
	 * @param partitionDir The partition directory to delete
	 * @return true if deletion was successful, false otherwise
	 */
	private boolean deletePartitionDirectory(Path partitionDir) {
		try {
			deleteDirectoryRecursively(partitionDir);
			logger.debug("Deleted partition directory: {}", partitionDir.getFileName());
			return true;
		} catch (IOException e) {
			logger.error("Failed to delete partition directory: {} - {}", partitionDir, e.getMessage(), e);
			// Continue with other directories even if one fails
			return false;
		}
	}

	private void deleteDirectoryRecursively(Path directory) throws IOException {
		BatchUtils.deleteDirectoryRecursively(directory);
	}

	/**
	 * Validates the consolidated ZIP file to ensure it was created successfully and contains valid content before
	 * cleanup of interim files.
	 */
	public boolean validateConsolidatedZip(Path zipPath) {
		logger.debug("Validating consolidated ZIP file: {}", zipPath);

		// Check if file exists
		if (!Files.exists(zipPath)) {
			logger.error("ZIP file does not exist: {}", zipPath);
			return false;
		}

		// Check if file is not empty
		long fileSize;
		try {
			fileSize = Files.size(zipPath);
			if (fileSize == 0) {
				logger.error("ZIP file is empty: {}", zipPath);
				return false;
			}
			logger.debug("ZIP file size: {} bytes", fileSize);
		} catch (IOException e) {
			logger.error("Failed to get ZIP file size: {} - {}", zipPath, e.getMessage(), e);
			return false;
		}

		// Validate ZIP structure and required content
		try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
			// Check if YieldTable.csv exists
			ZipEntry yieldTableEntry = zipFile.getEntry(BatchConstants.File.YIELD_TABLE_FILENAME);
			if (yieldTableEntry == null) {
				logger.error("ZIP file does not contain required file: {}", BatchConstants.File.YIELD_TABLE_FILENAME);
				return false;
			}

			logger.info(
					"ZIP file validation successful: {} (size: {} bytes, entries: {})", zipPath, fileSize,
					zipFile.size()
			);
			return true;

		} catch (ZipException e) {
			logger.error("ZIP file is corrupted or invalid: {} - {}", zipPath, e.getMessage(), e);
			return false;
		} catch (IOException e) {
			logger.error("Failed to validate ZIP file: {} - {}", zipPath, e.getMessage(), e);
			return false;
		}
	}
}
