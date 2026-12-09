package ua.edu.ukma.candidai.notification.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.notification.service.NotificationDispatcher;
import ua.edu.ukma.candidai.vacancy.VacancyStatusChangedEvent;

/**
 * Notifies the vacancy author when the vacancy status changes. {@code @ApplicationModuleListener} is async,
 * after-commit and transactional; with no event publication registry configured, events are in-memory only
 * and lost if the application stops before they are handled.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VacancyNotificationListener {

    private final NotificationDispatcher dispatcher;

    // Runs asynchronously after commit so notification failures remain isolated from vacancy persistence.
    @ApplicationModuleListener
    public void on(VacancyStatusChangedEvent event) {
        String subject = "Updated vacancy status: " + event.vacancyTitle();
        String body = String.format(
                "Your vacancy '%s' status was changed from %s to %s.",
                event.vacancyTitle(), event.oldStatus(), event.newStatus()
        );
        dispatcher.dispatch(event.authorId(), subject, body);
    }
}
