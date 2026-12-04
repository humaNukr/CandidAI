package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.common.util.CommonGenerator;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "candidai.batch.export.scheduled-enabled", havingValue = "true")
public class ApplicationExportScheduler {

    private final JobOperator jobOperator;
    private final Job applicationExportJob;
    private final CommonGenerator commonGenerator;

    @Scheduled(cron = "${candidai.batch.export.cron:0 0 2 * * ?}", zone = "Europe/Kyiv")
    @SchedulerLock(name = "ApplicationExportBatchJob", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void runScheduledExport() throws Exception {
        long timestamp = commonGenerator.now().toEpochMilli();
        JobParameters params = new JobParametersBuilder()
                .addLong("requestedAt", timestamp)
                .addString("outputFile", "scheduled-applications-export-" + timestamp + ".csv")
                .toJobParameters();
        JobExecution execution = jobOperator.start(applicationExportJob, params);
        log.info("[SCHEDULER] ApplicationExportBatchJob finished with status {}", execution.getStatus());
    }
}
