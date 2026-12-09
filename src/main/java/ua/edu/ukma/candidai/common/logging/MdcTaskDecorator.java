package ua.edu.ukma.candidai.common.logging;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Copies the caller's MDC (traceId, clientIp) into asynchronous tasks, so that logs written by
 * {@code @Async} / {@code @ApplicationModuleListener} handlers keep the trace of the originating request.
 * Spring Boot applies a unique {@link TaskDecorator} bean to the auto-configured application task executor.
 */
@Component
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> callerContext = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previousContext = MDC.getCopyOfContextMap();
            applyContext(callerContext);
            try {
                runnable.run();
            } finally {
                applyContext(previousContext);
            }
        };
    }

    private static void applyContext(Map<String, String> context) {
        if (context == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(context);
        }
    }
}
