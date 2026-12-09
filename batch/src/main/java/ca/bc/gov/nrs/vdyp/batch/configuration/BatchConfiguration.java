package ca.bc.gov.nrs.vdyp.batch.configuration;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.ItemWriteListener;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.launch.support.RunIdIncrementer;
import org.springframework.batch.core.launch.support.TaskExecutorJobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.item.ItemStreamReader;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.batch.support.transaction.ResourcelessTransactionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.lang.NonNull;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.DefaultTransactionAttribute;

import com.fasterxml.jackson.databind.ObjectMapper;

import ca.bc.gov.nrs.vdyp.batch.client.vdyp.VdypClient;
import ca.bc.gov.nrs.vdyp.batch.exception.BatchException;
import ca.bc.gov.nrs.vdyp.batch.exception.BatchMetricsException;
import ca.bc.gov.nrs.vdyp.batch.model.BatchChunkMetadata;
import ca.bc.gov.nrs.vdyp.batch.model.VDYPProjectionProgressUpdate;
import ca.bc.gov.nrs.vdyp.batch.ownership.JobOwnershipService;
import ca.bc.gov.nrs.vdyp.batch.service.BatchMetricsCollector;
import ca.bc.gov.nrs.vdyp.batch.service.BatchProjectionService;
import ca.bc.gov.nrs.vdyp.batch.service.BatchResultAggregationService;
import ca.bc.gov.nrs.vdyp.batch.service.DownloadAndPartitionTasklet;
import ca.bc.gov.nrs.vdyp.batch.service.PrioritizationPauseTracker;
import ca.bc.gov.nrs.vdyp.batch.service.ResultPersistenceTasklet;
import ca.bc.gov.nrs.vdyp.batch.service.ThreadReservationService;
import ca.bc.gov.nrs.vdyp.batch.util.BatchConstants;
import ca.bc.gov.nrs.vdyp.batch.util.BatchUtils;

/**
 * Central configuration class for the VDYP batch processing system.
 */
@Configuration
public class BatchConfiguration {

	private static final Logger logger = LoggerFactory.getLogger(BatchConfiguration.class);

	private final JobRepository jobRepository;
	private final BatchMetricsCollector metricsCollector;
	private final BatchProperties batchProperties;
	private final BatchResultAggregationService resultAggregationService;
	private final JobOwnershipService ownershipService;

	/**
	 * Transaction manager for tasklets that only touch files or remote services (COMS, the VDYP backend). These
	 * tasklets do no database writes that must roll back together, so they run without an open database transaction: no
	 * connection is held for the length of the tasklet and no transaction deadline applies. Spring Batch still saves
	 * step state through the job repository's own short transactions.
	 */
	private final PlatformTransactionManager fileTaskletTransactionManager = new ResourcelessTransactionManager();

	public BatchConfiguration(
			JobRepository jobRepository, BatchMetricsCollector metricsCollector, BatchProperties batchProperties,
			BatchResultAggregationService resultAggregationService, JobOwnershipService ownershipService
	) {
		this.jobRepository = jobRepository;
		this.metricsCollector = metricsCollector;
		this.batchProperties = batchProperties;
		this.resultAggregationService = resultAggregationService;
		this.ownershipService = ownershipService;
	}

	@Bean(name = "asyncJobLauncher")
	public JobLauncher asyncJobLauncher(@Qualifier("taskExecutor") TaskExecutor taskExecutor) throws Exception {
		TaskExecutorJobLauncher jobLauncher = new TaskExecutorJobLauncher();
		jobLauncher.setJobRepository(jobRepository);
		jobLauncher.setTaskExecutor(taskExecutor);
		jobLauncher.afterPropertiesSet();
		logger.trace("Asynchronous JobLauncher created successfully");
		return jobLauncher;
	}

	@Bean
	@StepScope
	public BatchRetryPolicy retryPolicy() {
		int maxAttempts = batchProperties.getRetry().getMaxAttempts();
		int backoffPeriod = batchProperties.getRetry().getBackoffPeriod();
		logger.trace("Creating BatchRetryPolicy with maxAttempts={}, backoffPeriod={}", maxAttempts, backoffPeriod);
		return new BatchRetryPolicy(maxAttempts, backoffPeriod, metricsCollector);
	}

	@Bean
	@StepScope
	public BatchSkipPolicy skipPolicy() {
		int maxSkipCount = batchProperties.getSkip().getMaxCount();
		logger.trace("Creating BatchSkipPolicy with maxSkipCount={}", maxSkipCount);
		return new BatchSkipPolicy(maxSkipCount, metricsCollector);
	}

	/**
	 * Task executor for parallel processing
	 */
	@Bean
	public ThreadPoolTaskExecutor taskExecutor() {
		int corePoolSize = batchProperties.getThreadPool().getCorePoolSize();
		int maxPoolSizeMultiplier = batchProperties.getThreadPool().getMaxPoolSizeMultiplier();
		String threadNamePrefix = batchProperties.getThreadPool().getThreadNamePrefix();
		int awaitTerminationSeconds = batchProperties.getThreadPool().getAwaitTerminationSeconds();

		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(corePoolSize);
		executor.setMaxPoolSize(corePoolSize * maxPoolSizeMultiplier);
		executor.setQueueCapacity(corePoolSize);
		executor.setThreadNamePrefix(threadNamePrefix);
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
		// BatchShutdownDrainService (phase 900) owns the graceful wait. Stop this executor only after that drain.
		executor.setPhase(800);
		executor.setWaitForTasksToCompleteOnShutdown(false);
		executor.setAwaitTerminationSeconds(awaitTerminationSeconds);
		executor.initialize();
		return executor;
	}

	@Bean
	public DynamicPartitioner dynamicPartitioner() {
		return new DynamicPartitioner();
	}

	@Bean
	public DynamicPartitionHandler dynamicPartitionHandler(
			@Qualifier("taskExecutor") TaskExecutor taskExecutor, Step workerStep,
			DynamicPartitioner dynamicPartitioner, BatchProperties batchProperties
	) {
		return new DynamicPartitionHandler(taskExecutor, workerStep, dynamicPartitioner, batchProperties);
	}

	@Bean
	public Step masterStep(
			@Qualifier("taskExecutor") TaskExecutor taskExecutor, Step workerStep,
			DynamicPartitioner dynamicPartitioner, DynamicPartitionHandler dynamicPartitionHandler
	) {
		return new StepBuilder(BatchConstants.Job.MASTER_STEP_NAME, jobRepository) //
				.partitioner(BatchConstants.Job.WORKER_STEP_NAME, dynamicPartitioner)
				.partitionHandler(dynamicPartitionHandler).build();
	}

	@Bean
	public Step fetchAndPartitionFilesStep(
			DownloadAndPartitionTasklet tasklet, PlatformTransactionManager transactionManager
	) {
		return new StepBuilder(BatchConstants.Job.FETCH_AND_PARTITION_FILES_STEP_NAME, jobRepository)
				.tasklet(tasklet, transactionManager).build();
	}

	/**
	 * Worker step with metrics collection
	 */
	@Bean
	public Step workerStep(
			BatchRetryPolicy retryPolicy, BatchSkipPolicy skipPolicy, PlatformTransactionManager transactionManager,
			BatchMetricsCollector metricsCollector, BatchProperties batchProperties,
			BatchProjectionService batchProjectionService, ItemStreamReader<BatchChunkMetadata> partitionReader,
			BatchItemWriter partitionWriter, BatchItemProcessor batchItemProcessor,
			ChunkWriteListener chunkWriteListener
	) {

		// Spring Batch chunk size must be 1 because each BatchChunkMetadata represents a chunk of records
		int stepChunkSize = 1;
		logger.trace(
				"Worker step configured with Spring Batch chunk size: {} (each metadata item contains {} records)",
				stepChunkSize, batchProperties.getReader().getDefaultChunkSize()
		);

		return new StepBuilder(BatchConstants.Job.WORKER_STEP_NAME, jobRepository)
				.<BatchChunkMetadata, BatchChunkMetadata>chunk(stepChunkSize, transactionManager)
				.transactionAttribute(taskletTransactionAttribute()).reader(partitionReader)
				.processor(batchItemProcessor).writer(partitionWriter).listener(partitionWriter).listener(retryPolicy)
				.listener(skipPolicy).faultTolerant().retryPolicy(retryPolicy).skipPolicy(skipPolicy)
				.listener(new StepExecutionListener() {
					@Override
					@SuppressWarnings("java:S2637") // jobGuid, jobExecutionId, partitionName cannot be null in batch
													// context
					public void beforeStep(@NonNull StepExecution stepExecution) {
						String partitionName = stepExecution.getExecutionContext()
								.getString(BatchConstants.Partition.NAME);

						Long jobExecutionId = stepExecution.getJobExecutionId();
						String jobGuid = stepExecution.getJobExecution().getJobParameters()
								.getString(BatchConstants.Job.GUID);

						try {
							metricsCollector.initializePartitionMetrics(jobExecutionId, jobGuid, partitionName);
						} catch (BatchException e) {
							logger.error("Failed to initialize partition metrics: {}", e.getMessage());
						}

						logger.trace(
								"[{}] [GUID: {}] VDYP Worker step starting for job execution ID: {}", partitionName,
								jobGuid, jobExecutionId
						);
					}

					@Override
					@SuppressWarnings("java:S2637") // jobGuid, jobExecutionId, partitionName cannot be null in batch
													// context
					public ExitStatus afterStep(@NonNull StepExecution stepExecution) {
						String partitionName = stepExecution.getExecutionContext()
								.getString(BatchConstants.Partition.NAME);
						Long jobExecutionId = stepExecution.getJobExecutionId();
						String jobGuid = stepExecution.getJobExecution().getJobParameters()
								.getString(BatchConstants.Job.GUID);

						// Complete partition metrics
						try {
							metricsCollector.completePartitionMetrics(
									jobExecutionId, jobGuid, partitionName, stepExecution.getWriteCount(),
									stepExecution.getExitStatus().getExitCode()
							);
						} catch (BatchMetricsException e) {
							logger.error("Failed to complete partition metrics: {}", e.getMessage());
						}

						logger.trace(
								"[{}] [GUID: {}] VDYP Worker step completed for job execution ID: {}. Read: {}, Written: {}, Skipped: {}",
								partitionName, jobGuid, jobExecutionId, stepExecution.getReadCount(),
								stepExecution.getWriteCount(), stepExecution.getSkipCount()
						);

						return stepExecution.getExitStatus();
					}
				}).listener((StepExecutionListener) chunkWriteListener) //
				.listener((ItemWriteListener<? super BatchChunkMetadata>) chunkWriteListener) //
				.listener((SkipListener<? super BatchChunkMetadata, ? super BatchChunkMetadata>) chunkWriteListener) //
				.build();
	}

	@Bean
	@StepScope
	public ChunkWriteListener chunkWriteListener() {
		return new ChunkWriteListener();
	}

	/**
	 * Declare vdypJobMetricListener bean for use in job configuration
	 */
	@Bean
	public VDYPJobMetricListener vdypJobMetricListener(
			BatchMetricsCollector metricsCollector, BatchProperties batchProperties,
			BatchResultAggregationService resultAggregationService, JobOwnershipService ownershipService,
			PrioritizationPauseTracker pauseTracker, ThreadReservationService threadReservationService
	) {
		return new VDYPJobMetricListener(
				metricsCollector, batchProperties, resultAggregationService, ownershipService, pauseTracker,
				threadReservationService
		);
	}

	/**
	 * Declare vdypJobFailedListener bean for use in job configuration
	 */
	@Bean
	public VDYPJobFailedListener vdypJobFailedListener(VdypClient vdypClient) {
		return new VDYPJobFailedListener(vdypClient);
	}

	/**
	 * VDYP Batch Job with metrics initialization Only created when explicitly enabled via property
	 */
	@Bean
	@ConditionalOnProperty(name = "batch.job.auto-create", havingValue = "true", matchIfMissing = false)
	public Job partitionedJob(
			BatchJobExecutionListener loggingListener, VDYPJobMetricListener metricListener, Step masterStep,
			Step postProcessingStep, PlatformTransactionManager transactionManager
	) {
		return new JobBuilder("VdypPartitionedJob", jobRepository) //
				.incrementer(new RunIdIncrementer()) //
				.start(masterStep) //
				.next(postProcessingStep) //
				.listener(metricListener) //
				.listener(loggingListener).build();
	}

	/**
	 * VDYP Batch Job that fetches files from s3 and partitions them before processing
	 */
	@Bean
	@ConditionalOnProperty(name = "batch.job.auto-create", havingValue = "true", matchIfMissing = false)
	public Job fetchAndPartitionJob(
			BatchJobExecutionListener loggingListener, VDYPJobMetricListener metricListener,
			VDYPJobFailedListener vdypJobFailedListener, Step fetchAndPartitionFilesStep, Step masterStep,
			Step postProcessingStep, Step persistResultFileStep, PlatformTransactionManager transactionManager

	) {
		return new JobBuilder("VdypFetchAndPartitionJob", jobRepository) //
				.incrementer(new RunIdIncrementer()) //
				.start(fetchAndPartitionFilesStep) //
				.next(masterStep) //
				.next(postProcessingStep) //
				.next(persistResultFileStep) //
				.listener(metricListener) //
				.listener(loggingListener) //
				.listener(vdypJobFailedListener) //
				.build();
	}

	@Bean
	@StepScope
	public ItemStreamReader<BatchChunkMetadata> partitionReader(
			@Value("#{stepExecutionContext['partitionName']}") String partitionName,
			@Value("#{stepExecution.jobExecutionId}") Long jobExecutionId,
			@Value("#{jobParameters['" + BatchConstants.Job.GUID + "']}") String jobGuid,
			@Value("#{jobParameters['" + BatchConstants.Chunk.SIZE + "']}") Long configuredChunkSize,
			BatchProperties batchProperties
	) {
		int chunkSize = resolveChunkSize(configuredChunkSize, batchProperties);
		logger.trace(
				"[GUID: {}, Execution ID: {}, Partition: {}] Using BatchItemReader with chunk size: {}", jobGuid,
				jobExecutionId, partitionName, chunkSize
		);
		return new BatchItemReader(partitionName, jobExecutionId, jobGuid, chunkSize);
	}

	private int resolveChunkSize(Long configuredChunkSize, BatchProperties batchProperties) {
		if (configuredChunkSize != null) {
			return Math.max(configuredChunkSize.intValue(), 1);
		}
		return Math.max(batchProperties.getReader().getDefaultChunkSize(), 1);
	}

	@Bean
	@StepScope
	public BatchItemProcessor batchItemProcessor(BatchMetricsCollector metricsCollector) {
		return new BatchItemProcessor(metricsCollector);
	}

	@Bean
	@StepScope
	public BatchItemWriter partitionWriter(BatchProjectionService batchProjectionService, ObjectMapper objectMapper) {
		return new BatchItemWriter(batchProjectionService, objectMapper, ownershipService);
	}

	/**
	 * Post-processing step that aggregates results from all partitions into a single consolidated ZIP file. This step
	 * runs after all worker partitions have completed successfully. It runs with no database transaction because the
	 * tasklet only reads the ownership lease and works on files, and a very large job can take longer than any
	 * reasonable transaction timeout.
	 */
	@Bean
	public Step postProcessingStep() {
		return new StepBuilder(BatchConstants.Job.POST_PROCESSING_STEP_NAME, jobRepository)
				.tasklet(resultAggregationTasklet(), fileTaskletTransactionManager)
				.transactionAttribute(rollbackOnAnyExceptionAttribute()).build();
	}

	private DefaultTransactionAttribute taskletTransactionAttribute() {
		DefaultTransactionAttribute transactionAttribute = rollbackOnAnyExceptionAttribute();
		transactionAttribute.setTimeout(1800); // 30 minutes
		return transactionAttribute;
	}

	/**
	 * Rolls back on every exception, including checked BatchExceptions, so that TaskletStep rethrows the failure
	 * instead of committing and repeating the tasklet.
	 */
	private DefaultTransactionAttribute rollbackOnAnyExceptionAttribute() {
		return new DefaultTransactionAttribute() {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean rollbackOn(Throwable ex) {
				return true;
			}
		};
	}

	/**
	 * Tasklet that performs result aggregation by collecting all partition results and creating a single consolidated
	 * output ZIP file.
	 */
	@Bean
	@StepScope
	public Tasklet resultAggregationTasklet() {
		return (contribution, chunkContext) -> {
			var stepExecution = chunkContext.getStepContext().getStepExecution();
			Long jobExecutionId = stepExecution.getJobExecutionId();
			String jobGuid = stepExecution.getJobExecution().getJobParameters().getString(BatchConstants.Job.GUID);
			logger.info("[GUID: {}] Starting result aggregation for job execution: {}", jobGuid, jobExecutionId);

			// Get job parameters for aggregation
			JobExecution jobExecution = stepExecution.getJobExecution();
			ownershipService.assertCurrentOwner(jobExecution);
			String jobTimestamp = jobExecution.getJobParameters().getString(BatchConstants.Job.TIMESTAMP);
			String jobBaseDir = jobExecution.getJobParameters().getString(BatchConstants.Job.BASE_DIR);
			LocalDateTime startTime = jobExecution.getStartTime();
			ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
			Duration duration = Duration.between(startTime == null ? now : startTime.atZone(ZoneOffset.UTC), now);

			boolean cleanupEnabled = batchProperties.getPartition().getInterimDirsCleanupEnabled();

			// Delete input partition directories first: they are no longer needed once the worker
			// steps have finished, so there is no reason to wait until the output ZIP is built and
			// validated before reclaiming that storage.
			if (cleanupEnabled) {
				Path jobBasePath = Paths.get(jobBaseDir);
				resultAggregationService.cleanupInputPartitionDirectories(jobBasePath);
				logger.info(
						"[GUID: {}] Input partition directories cleanup completed for job: {}", jobGuid, jobExecutionId
				);
			} else {
				logger.info(
						"[GUID: {}] Cleanup is disabled. Skipping cleanup of input partition directories for job: {}",
						jobGuid, jobExecutionId
				);
			}

			VDYPProjectionProgressUpdate finalProgress = BatchUtils.buildFinalProgress(jobGuid, jobExecution);
			// Execute aggregation
			Path consolidatedZip = resultAggregationService.aggregateResultsFromJobDir(
					jobExecutionId, jobGuid, jobBaseDir, jobTimestamp, finalProgress, duration,
					jobExecution.getJobParameters()
			);

			stepExecution.getExecutionContext().putString("consolidatedOutputPath", consolidatedZip.toString());

			logger.info(
					"[GUID: {}] Result aggregation completed successfully for job execution: {}. Consolidated output: {}",
					jobGuid, jobExecutionId, consolidatedZip
			);

			// Clean up output partition directories after successful zip creation and validation
			if (cleanupEnabled) {
				if (resultAggregationService.validateConsolidatedZip(consolidatedZip)) {

					Path jobBasePath = Paths.get(jobBaseDir);
					resultAggregationService.cleanupOutputPartitionDirectories(jobBasePath);

					logger.info(
							"[GUID: {}] Output partition directories cleanup completed for job: {}", jobGuid,
							jobExecutionId
					);
				} else {
					logger.warn(
							"[GUID: {}] Consolidated ZIP file validation failed for job: {}. Skipping cleanup to preserve interim files for debugging.",
							jobGuid, jobExecutionId
					);
				}
			} else {
				logger.info(
						"[GUID: {}] Cleanup is disabled. Skipping cleanup of output partition directories for job: {}",
						jobGuid, jobExecutionId
				);
			}

			return RepeatStatus.FINISHED;
		};
	}

	/**
	 * Uploads the consolidated result ZIP to COMS and marks the projection complete through the VDYP backend. It runs
	 * with no database transaction because the tasklet only reads the ownership lease and calls remote services.
	 */
	@Bean
	public Step persistResultFileStep(ResultPersistenceTasklet tasklet) {
		return new StepBuilder(BatchConstants.Job.PERSIST_RESULT_FILE_STEP_NAME, jobRepository)
				.tasklet(tasklet, fileTaskletTransactionManager).transactionAttribute(rollbackOnAnyExceptionAttribute())
				.build();
	}

}
