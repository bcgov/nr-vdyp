package ca.bc.gov.nrs.vdyp.ecore.projection;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.AbstractProjectionRequestException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonExecutionException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.PolygonValidationException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.ProjectionRequestValidationException;
import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.Parameters.ExecutionOption;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProgressFrequency;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ProjectionRequestKind;
import ca.bc.gov.nrs.vdyp.ecore.model.v1.ValidationMessage;
import ca.bc.gov.nrs.vdyp.ecore.projection.AlertCounts.AlertType;
import ca.bc.gov.nrs.vdyp.ecore.projection.input.AbstractPolygonStream;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.logging.RequestDebugLog;

public class ProjectionRunner implements Closeable {

	private static final Logger logger = LoggerFactory.getLogger(ProjectionRunner.class);

	public static final String FORWARD_POLYGON_ENTRY_NAME = "ForwardPolygon";
	public static final String FORWARD_SPECIES_ENTRY_NAME = "ForwardSpecies";
	public static final String FORWARD_UTILIZATION_ENTRY_NAME = "ForwardUtilization";
	public static final String FORWARD_COMPATIBILITY_ENTRY_NAME = "ForwardCompatibility";
	public static final String BACK_POLYGON_ENTRY_NAME = "BackPolygon";
	public static final String BACK_SPECIES_ENTRY_NAME = "BackSpecies";
	public static final String BACK_UTILIZATION_ENTRY_NAME = "BackUtilization";

	private static final Map<String, String> entryNameToFileNameMap = new HashMap<>();

	static {
		entryNameToFileNameMap.put(FORWARD_POLYGON_ENTRY_NAME, "vp_grow.dat");
		entryNameToFileNameMap.put(FORWARD_SPECIES_ENTRY_NAME, "vs_grow.dat");
		entryNameToFileNameMap.put(FORWARD_UTILIZATION_ENTRY_NAME, "vu_grow.dat");
		entryNameToFileNameMap.put(FORWARD_COMPATIBILITY_ENTRY_NAME, "vc_grow.dat");
		entryNameToFileNameMap.put(BACK_POLYGON_ENTRY_NAME, "vp_back.dat");
		entryNameToFileNameMap.put(BACK_SPECIES_ENTRY_NAME, "vs_back.dat");
		entryNameToFileNameMap.put(BACK_UTILIZATION_ENTRY_NAME, "vu_back.dat");
	}

	private final ProjectionContext context;

	public ProjectionRunner(ProjectionRequestKind kind, String projectionId, Parameters parameters, Boolean isTrialRun)
			throws AbstractProjectionRequestException {
		this.context = new ProjectionContext(kind, projectionId, parameters, isTrialRun);
	}

	int nPolygonsProcessed = 0;
	int nPolygonsSkipped = 0;

	public void run(Map<String, InputStream> streams) throws ProjectionRequestValidationException {
		run(streams, context.isTrialRun() ? new StubComponentRunner() : new RealComponentRunner());
	}

	void run(Map<String, InputStream> streams, ComponentRunner componentRunner)
			throws ProjectionRequestValidationException {

		try (
				RequestDebugLog debugLog = new RequestDebugLog(
						context.getParams().containsOption(ExecutionOption.DO_ENABLE_DEBUG_LOGGING)
								? context.getExecutionFolder().resolve("DebugLog.txt") : null
				)
		) {
			runProjection(streams, componentRunner);
		}
	}

	private void runProjection(Map<String, InputStream> streams, ComponentRunner componentRunner)
			throws ProjectionRequestValidationException {
		context.startRun();

		try {
			logger.debug("{}", context.getParams().toString());
			logApplicationMetadata();

			AbstractPolygonStream polygonStream = AbstractPolygonStream.build(context, streams);

			Integer progressPeriod = context.getParams().getProgressFrequency().getIntValue();
			boolean reportProgressByPeriod = progressPeriod != null;

			Polygon polygon = null;
			String lastMapsheet = "";
			String lastMaintainer = "";

			nPolygonsProcessed = 0;
			nPolygonsSkipped = 0;

			while (polygonStream.hasNextPolygon()) {
				polygon = null;
				// Alert types this polygon had. A Set, so each type counts the polygon only once.
				Set<AlertType> polygonAlertTypes = EnumSet.noneOf(AlertType.class);
				try {
					polygon = polygonStream.getNextPolygon();

					if (ProgressFrequency.MAPSHEET.equals(context.getParams().getProgressFrequency())
							&& !lastMapsheet.equals(polygon.getMapSheet())
							&& !lastMaintainer.equals(polygon.getDistrict())) {

						lastMapsheet = polygon.getMapSheet();
						lastMaintainer = polygon.getDistrict();

						String message = MessageFormat
								.format("Processing Map Sheet: \"{0}\", \"{1}\"...", lastMaintainer, lastMapsheet);

						context.getProgressLog().addMessage(message);
						logger.debug(message);
					}

					try {

						if (ProgressFrequency.POLYGON.equals(context.getParams().getProgressFrequency())) {

							String message = MessageFormat.format(
									"{4} Polygon {0,number,#}: \"{1}\", \"{2}\"-{3,number,#}", polygon.getFeatureId(),
									lastMaintainer, lastMapsheet, polygon.getPolygonNumber(),
									polygon.getDoAllowProjection() ? "Processing" : "Skipping"
							);

							context.getProgressLog().addMessage(message);
							logger.debug(message);
						}

						if (polygon.getDoAllowProjection()) {

							nPolygonsProcessed += 1;
							PolygonProjectionRunner.of(polygon, context, componentRunner).project();

						} else {
							nPolygonsSkipped += 1;
						}

						int nPolygonsSeen = nPolygonsProcessed + nPolygonsSkipped;
						if (reportProgressByPeriod && nPolygonsSeen % progressPeriod == 0) {
							String message = MessageFormat.format("Processed {0} polygons...", nPolygonsSeen);
							context.getProgressLog().addMessage(message);
							logger.debug(message);
						}

					} catch (YieldTableGenerationException e) {
						// A failed polygon must not discard the other polygons' output in this chunk.
						logger.error("{}: Yield Table generation failed", polygon, e);
						logValidationMessages(e, polygonAlertTypes);
					} catch (PolygonExecutionException e) {
						if (e.getCause() instanceof PolygonValidationException pve) {
							throw pve;
						}
						logValidationMessages(e, polygonAlertTypes);
					}
				} catch (PolygonValidationException e) {
					logValidationMessages(e, polygonAlertTypes);

				} finally {
					// Log Error and warning messages even if they don't result in an exception being thrown
					if (polygon != null) {
						for (var message : polygon.getMessages()) {
							AlertType alertType = AlertType.of(message.getSeverity());
							context.logAlertMessage(alertType, message.toString());
							polygonAlertTypes.add(alertType);
						}
					} else {
						// The record failed validation before a Polygon could even be built, so it was never
						// counted by nPolygonsProcessed/nPolygonsSkipped above. Count it as skipped so the
						// processed/skipped totals reconcile with the number of records actually seen.
						nPolygonsSkipped += 1;
					}
					context.recordPolygonAlertTypes(polygonAlertTypes);
				}
			}

			// Messages for input rows that match no polygon: counted as Error messages, but not in any polygon count.
			for (var message : polygonStream.drainRemainingValidationMessages()) {
				context.logAlertMessage(AlertType.ERROR, message.getMessage());
			}

			int nPolygonsSeen = nPolygonsProcessed + nPolygonsSkipped;
			if (reportProgressByPeriod && nPolygonsSeen % progressPeriod != 0) {
				String message = MessageFormat.format("Processed {0} polygons...", nPolygonsSeen);
				context.getProgressLog().addMessage(message);
			}

			if (!ProgressFrequency.NEVER.equals(context.getParams().getProgressFrequency())) {
				context.getProgressLog().addMessage(
						"Processing summary: {0} polygons processed + {1} skipped = {2} seen", nPolygonsProcessed,
						nPolygonsSkipped, nPolygonsProcessed + nPolygonsSkipped
				);
			}
		} finally {
			context.endRun();
		}
	}

	/**
	 * Logs each of the given exception's validation messages to the error log, one line per message. If the exception
	 * carries a separate polygon/layer context prefix (see AbstractProjectionRequestException.getContextPrefix()), that
	 * prefix is prepended to each line; otherwise the message is logged as-is, since in that case any such context was
	 * already baked into the message itself at construction time. Validation messages are always counted as ERROR
	 * alerts.
	 */
	private void logValidationMessages(AbstractProjectionRequestException e, Set<AlertType> polygonAlertTypes) {
		String contextPrefix = e.getContextPrefix();
		for (ValidationMessage m : e.getValidationMessages()) {
			context.logAlertMessage(AlertType.ERROR, m.getErrorLogMessage(contextPrefix));
			polygonAlertTypes.add(AlertType.ERROR);
		}
	}

	/**
	 * Port of VDYP7 'Console_LogMetadata': log the compile time metadata of the modules taking part in the projection,
	 * at debug level and at the VDYP7Console default metadata level ('Version'). Failing to read the metadata never
	 * fails the projection.
	 */
	private void logApplicationMetadata() {
		if (logger.isDebugEnabled()) {
			try {
				for (String line : ApplicationMetadata
						.lines(ApplicationMetadata.LEVEL_TO_LOG, 0, ApplicationMetadata.defaultComponents())) {
					logger.debug(line);
				}
			} catch (RuntimeException e) {
				logger.warn("Unable to log application metadata", e);
			}
		}
	}

	public static record ProjectionResultsKey(String polygonId, String projectionType, String entryName) {
		@Override
		public String toString() {
			return polygonId + '-' + projectionType + '-' + entryName;
		}
	};

	public Iterator<Entry<ProjectionResultsKey, Path>> getProjectionResults() {

		var projectionResults = new HashMap<ProjectionResultsKey, Path>();

		if (context.getParams().containsOption(ExecutionOption.DO_INCLUDE_PROJECTION_FILES)) {

			try (var polygonFolders = Files.list(context.getExecutionFolder()).filter(e -> Files.isDirectory(e))) {
				for (var polygonFolder : polygonFolders.toList()) {

					try (var projectionTypeFolders = Files.list(polygonFolder).filter(e -> Files.isDirectory(e))) {
						for (var projectionTypeFolder : projectionTypeFolders.toList()) {

							for (var entry : entryNameToFileNameMap.entrySet()) {

								Path expectedFileName = Path.of(projectionTypeFolder.toString(), entry.getValue());
								if (Files.exists(expectedFileName) && Files.isRegularFile(expectedFileName)) {
									var polygonId = polygonFolder.getName(polygonFolder.getNameCount() - 1);
									var projectionType = projectionTypeFolder
											.getName(projectionTypeFolder.getNameCount() - 1);
									var key = new ProjectionResultsKey(
											polygonId.toString(), projectionType.toString(), entry.getKey()
									);

									projectionResults.put(key, expectedFileName);
								}
							}
						}
					}
				}
			} catch (IOException e) {
				logger.warn("Unable to create Projection Results map", e);
			}
		}

		return projectionResults.entrySet().iterator();
	}

	public InputStream getProgressStream() {
		return context.getProgressLog().getAsStream();
	}

	public int getErrorLogCount() {
		return context.getErrorLogCount();
	}

	public AlertCounts getAlertCounts() {
		return context.getAlertCounts();
	}

	public InputStream getErrorStream() {
		return context.getErrorLogStream();
	}

	public InputStream getDebugStream() throws IOException {
		return Files.newInputStream(context.getExecutionFolder().resolve("DebugLog.txt"));
	}

	public ProjectionContext getContext() {
		return context;
	}

	public int getLastRunPolygonsSeen() {
		return nPolygonsProcessed + nPolygonsSkipped;
	}

	public int getLastRunPolygonsProcessed() {
		return nPolygonsProcessed;
	}

	public int getLastRunPolygonsSkipped() {
		return nPolygonsSkipped;
	}

	@Override
	public void close() {
		context.close();
	}
}
