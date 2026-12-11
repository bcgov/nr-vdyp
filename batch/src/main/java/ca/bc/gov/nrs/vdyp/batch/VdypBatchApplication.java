package ca.bc.gov.nrs.vdyp.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.event.EventListener;

import ca.bc.gov.nrs.vdyp.batch.model.BatchChunkMetadata;
import ca.bc.gov.nrs.vdyp.batch.model.BatchMetrics;

@ConfigurationPropertiesScan
@SpringBootApplication
@RegisterReflectionForBinding({ BatchChunkMetadata.class, BatchMetrics.class })
public class VdypBatchApplication {
	private static final Logger logger = LoggerFactory.getLogger(VdypBatchApplication.class);

	public static void main(String[] args) {
		SpringApplication.run(VdypBatchApplication.class, args);
	}

	/**
	 * This method is called once when the application is fully started and ready. Using ApplicationReadyEvent ensures
	 * the startup message is shown only once, not on every batch job execution.
	 */
	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		String separator = "============================================================";
		logger.info(separator);
		logger.info("VDYP Batch Processing Service Started!");
		logger.info("API Endpoints:");
		logger.info("  POST   /api/batch/startWithGUIDs  - Start batch job with GUIDs");
		logger.info("  POST   /api/batch/stop/{{jobGuid}}     - Stop batch job");
		logger.info("  POST   /api/batch/status/{{jobGuid}}     - Query job status");
		logger.info("  GET    /api/batch/health          - Health check");
		logger.info(separator);
	}
}
