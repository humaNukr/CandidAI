package ua.edu.ukma.candidai.common.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class MdcTaskDecoratorTest {

    private final MdcTaskDecorator decorator = new MdcTaskDecorator();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    @DisplayName("decorate should propagate caller MDC to the worker thread and clean it up afterwards")
    void givenCallerTraceId_decorate_shouldPropagateMdcAndRestoreWorkerContext() throws Exception {
        MDC.put(TraceIdFilter.TRACE_ID_MDC_KEY, "trace-123");
        AtomicReference<String> traceInTask = new AtomicReference<>();
        Runnable decorated = decorator.decorate(() -> traceInTask.set(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY)));

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            CompletableFuture.runAsync(decorated, executor).get();
            String traceAfterTask = CompletableFuture
                    .supplyAsync(() -> MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY), executor)
                    .get();

            assertThat(traceInTask.get()).isEqualTo("trace-123");
            assertThat(traceAfterTask).isNull();
        }
    }

    @Test
    @DisplayName("decorate should run the task with an empty MDC when the caller has no context")
    void givenNoCallerContext_decorate_shouldRunWithEmptyMdc() {
        AtomicReference<String> traceInTask = new AtomicReference<>("not-run");
        Runnable decorated = decorator.decorate(() -> traceInTask.set(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY)));

        MDC.put(TraceIdFilter.TRACE_ID_MDC_KEY, "worker-own");
        decorated.run();

        assertThat(traceInTask.get()).isNull();
        assertThat(MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY)).isEqualTo("worker-own");
    }
}
