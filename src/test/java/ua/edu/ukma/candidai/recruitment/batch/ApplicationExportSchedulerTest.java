package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationExportSchedulerTest {

    @Mock
    private BatchJobService batchJobService;

    @InjectMocks
    private ApplicationExportScheduler scheduler;

    @Test
    void runScheduledExport_shouldDelegateToBatchJobService() throws Exception {
        BatchJobExecutionResponse response = new BatchJobExecutionResponse(
                1L,
                "applicationExportJob",
                "COMPLETED",
                "COMPLETED",
                2L,
                2L,
                0L,
                "scheduled-applications-export-123.csv",
                LocalDateTime.now(),
                LocalDateTime.now()
        );
        when(batchJobService.launchScheduledApplicationExport()).thenReturn(response);

        scheduler.runScheduledExport();

        verify(batchJobService).launchScheduledApplicationExport();
    }
}
