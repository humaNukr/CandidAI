package ua.edu.ukma.candidai.recruitment.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "candidai.batch.export.scheduled-enabled", havingValue = "true")
public class ApplicationExportScheduler {

    private final BatchJobService batchJobService;

    // Opt-in daily export at 02:00 Kyiv time; ShedLock ensures only one node runs it per schedule window
    @Scheduled(cron = "${candidai.batch.export.cron:0 0 2 * * ?}", zone = "Europe/Kyiv")
    @SchedulerLock(name = "ApplicationExportBatchJob", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void runScheduledExport() {
        BatchJobExecutionResponse execution = batchJobService.launchScheduledApplicationExport();
        log.info("[SCHEDULER] ApplicationExportBatchJob finished with status {}", execution.status());
    }
}
