package ua.edu.ukma.candidai.recruitment.service.listener;

import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.recruitment.ApplicationStatusChangedEvent;
import ua.edu.ukma.candidai.recruitment.ApplicationSubmittedEvent;

/**
 * Logging-only listener for the recruitment module's own events (useful to trace the async event flow).
 *
 * <p>{@code @ApplicationModuleListener} = {@code @Async} + {@code @TransactionalEventListener(AFTER_COMMIT)}
 * + {@code @Transactional(REQUIRES_NEW)}: the handler runs on another thread, only if the publishing
 * transaction committed, in its own new transaction. No Spring Modulith event publication registry
 * (spring-modulith-events-jpa) is configured, so events live only in memory: a crash or shutdown between
 * commit and handling loses them, and failed handlers are not retried.
 */
@Slf4j
@Component
public class ApplicationEventListener {

    @ApplicationModuleListener
    public void onApplicationSubmitted(ApplicationSubmittedEvent event) {
        log.info("Async event received: Application {} submitted for vacancy {} by email {}",
                event.applicationId(), event.vacancyId(), event.email());
    }

    @ApplicationModuleListener
    public void onApplicationStatusChanged(ApplicationStatusChangedEvent event) {
        log.info("Async event received: Application {} status changed from {} to {} (comment: '{}')",
                event.applicationId(), event.previousStatus(), event.newStatus(), event.comment());
    }
}
