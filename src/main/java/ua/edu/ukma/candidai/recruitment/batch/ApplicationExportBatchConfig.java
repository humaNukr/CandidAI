package ua.edu.ukma.candidai.recruitment.batch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.data.RepositoryItemReader;
import org.springframework.batch.infrastructure.item.data.builder.RepositoryItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemWriter;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemWriterBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.model.Application;
import ua.edu.ukma.candidai.recruitment.repository.ApplicationRepository;
import ua.edu.ukma.candidai.vacancy.VacancyApi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Configuration
public class ApplicationExportBatchConfig {

    private static final int CHUNK_SIZE = 10;
    private static final int PAGE_SIZE = 10;
    private static final int SKIP_LIMIT = 5;
    private static final int RETRY_LIMIT = 2;

    @Bean
    public Job applicationExportJob(
            JobRepository jobRepository,
            Step prepareExportDirectoryStep,
            Step exportApplicationsStep) {
        return new JobBuilder("applicationExportJob", jobRepository)
                .start(prepareExportDirectoryStep)
                .next(exportApplicationsStep)
                .build();
    }

    @Bean
    public Step prepareExportDirectoryStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            Tasklet prepareExportDirectoryTasklet) {
        return new StepBuilder("prepareExportDirectoryStep", jobRepository)
                .tasklet(prepareExportDirectoryTasklet, transactionManager)
                .build();
    }

    @Bean
    @StepScope
    public Tasklet prepareExportDirectoryTasklet(
            @Value("${candidai.batch.export.dir:./build/batch-exports}") String exportDir) {
        return (contribution, chunkContext) -> {
            Path dir = Path.of(exportDir);
            Files.createDirectories(dir);
            log.info("[BATCH] Ensured export directory exists: {}", dir.toAbsolutePath());
            return RepeatStatus.FINISHED;
        };
    }

    @Bean
    public Step exportApplicationsStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            RepositoryItemReader<Application> applicationExportReader,
            ItemProcessor<Application, ApplicationExportRow> applicationExportProcessor,
            FlatFileItemWriter<ApplicationExportRow> applicationExportWriter) {
        // Chunk-oriented step: read/process CHUNK_SIZE items, write them, commit one transaction per chunk (and
        // persist the reader position in the job repository, so a failed run can restart from the last chunk).
        // Fault tolerance: up to SKIP_LIMIT IllegalArgumentException rows (blank names) are skipped, one more fails
        // the step; TransientDataAccessException (brief DB glitch) is retried (limit RETRY_LIMIT) before failing.
        return new StepBuilder("exportApplicationsStep", jobRepository)
                .<Application, ApplicationExportRow>chunk(CHUNK_SIZE)
                .transactionManager(transactionManager)
                .reader(applicationExportReader)
                .processor(applicationExportProcessor)
                .writer(applicationExportWriter)
                .faultTolerant()
                .skip(IllegalArgumentException.class)
                .skipLimit(SKIP_LIMIT)
                .retry(TransientDataAccessException.class)
                .retryLimit(RETRY_LIMIT)
                .build();
    }

    // @StepScope: a new bean is created for each step execution, which allows late binding of jobParameters.
    @Bean
    @StepScope
    public RepositoryItemReader<Application> applicationExportReader(
            ApplicationRepository applicationRepository,
            @Value("#{jobParameters['status']}") String statusParam) {
        // Deterministic ordering by appliedAt + id prevents duplicates/gaps across paged reads
        Map<String, Sort.Direction> sorts = new LinkedHashMap<>();
        sorts.put("appliedAt", Sort.Direction.ASC);
        sorts.put("id", Sort.Direction.ASC);
        RepositoryItemReaderBuilder<Application> builder = new RepositoryItemReaderBuilder<Application>()
                .name("applicationExportReader")
                .repository(applicationRepository)
                .pageSize(PAGE_SIZE)
                .sorts(sorts);

        // Switch repository query dynamically depending on whether optional status filter was supplied
        if (statusParam != null && !statusParam.isBlank()) {
            ApplicationStatus status = ApplicationStatus.valueOf(statusParam.trim().toUpperCase());
            builder.methodName("findByStatus").arguments(List.of(status));
        } else {
            builder.methodName("findAll");
        }
        return builder.build();
    }

    @Bean
    public ItemProcessor<Application, ApplicationExportRow> applicationExportProcessor(VacancyApi vacancyApi) {
        return application -> {
            // Throw IllegalArgumentException so step skip policy drops corrupt records without failing the job
            if (application.getCandidateName() == null || application.getCandidateName().isBlank()) {
                throw new IllegalArgumentException(
                        "Skipping application " + application.getId() + " with blank candidate name");
            }
            String vacancyTitle = resolveVacancyTitle(vacancyApi, application);
            String score = application.getMatchingScore() != null
                    ? application.getMatchingScore().toString()
                    : "";
            return new ApplicationExportRow(
                    application.getId().toString(),
                    application.getVacancyId().toString(),
                    sanitizeCsv(vacancyTitle),
                    sanitizeCsv(application.getCandidateName()),
                    maskEmail(application.getEmail()),
                    application.getStatus().name(),
                    score,
                    application.getAppliedAt().toString()
            );
        };
    }

    @Bean
    @StepScope
    public FlatFileItemWriter<ApplicationExportRow> applicationExportWriter(
            @Value("${candidai.batch.export.dir:./build/batch-exports}") String exportDir,
            @Value("#{jobParameters['outputFile'] ?: 'applications-export.csv'}") String outputFile) {
        Path targetPath = Path.of(exportDir, outputFile);
        return new FlatFileItemWriterBuilder<ApplicationExportRow>()
                .name("applicationExportWriter")
                .resource(new FileSystemResource(targetPath))
                .headerCallback(writer -> writer.write(
                        "applicationId,vacancyId,vacancyTitle,candidateName,maskedEmail,"
                                + "status,matchingScore,appliedAt"))
                .delimited()
                .delimiter(",")
                .names("applicationId", "vacancyId", "vacancyTitle", "candidateName",
                        "maskedEmail", "status", "matchingScore", "appliedAt")
                // Safe to overwrite on retry/restart because each launch supplies a timestamped filename
                .shouldDeleteIfExists(true)
                .build();
    }

    private String resolveVacancyTitle(VacancyApi vacancyApi, Application application) {
        // Fall back gracefully so a missing/deleted vacancy never aborts the entire batch export
        try {
            return vacancyApi.getVacancyDetails(application.getVacancyId()).title();
        } catch (RuntimeException ex) {
            log.debug("[BATCH] Could not resolve vacancy title for {}: {}",
                    application.getVacancyId(), ex.getMessage());
            return "Unknown Vacancy";
        }
    }

    private String maskEmail(String email) {
        // Mask local-part characters to avoid exposing raw candidate PII in exported CSV files
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 1) {
            return "***" + email.substring(atIndex);
        }
        return email.charAt(0) + "***" + email.substring(atIndex);
    }

    private String sanitizeCsv(String value) {
        // Strip delimiters and line breaks to keep unquoted CSV columns well-formed
        if (value == null) {
            return "";
        }
        return value.replace(",", " ").replace("\r", " ").replace("\n", " ");
    }
}
