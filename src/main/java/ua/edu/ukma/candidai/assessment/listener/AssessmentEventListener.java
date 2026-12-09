package ua.edu.ukma.candidai.assessment.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.assessment.service.AssessmentService;
import ua.edu.ukma.candidai.recruitment.ApplicationSubmittedEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class AssessmentEventListener {

    private final AssessmentService assessmentService;

    // Runs asynchronously after the recruitment transaction commits (Spring Modulith event), so the new
    // application row is already visible; @ApplicationModuleListener also opens a new transaction (REQUIRES_NEW).
    @ApplicationModuleListener
    public void onApplicationSubmitted(ApplicationSubmittedEvent event) {
        log.info("Async event received: Application {} submitted for vacancy {}. Running screening.",
                event.applicationId(), event.vacancyId());
        try {
            assessmentService.executeScreening(event.applicationId());
        // Log and swallow: screening failures must not propagate to the async executor. No event publication
        // registry is configured, so the event is not persisted or retried; recruiters can re-run screening manually.
        } catch (Exception ex) {
            log.error("Failed to execute screening for application {}: {}",
                    event.applicationId(), ex.getMessage(), ex);
        }
    }
}
