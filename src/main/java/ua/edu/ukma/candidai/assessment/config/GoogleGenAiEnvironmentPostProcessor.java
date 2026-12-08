package ua.edu.ukma.candidai.assessment.config;

import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

public class GoogleGenAiEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String CHAT_MODEL_PROPERTY = "spring.ai.model.chat";
    private static final String API_KEY_PROPERTY = "spring.ai.google.genai.api-key";
    private static final String VERTEX_AI_PROPERTY = "spring.ai.google.genai.vertex-ai";
    private static final String PROJECT_ID_PROPERTY = "spring.ai.google.genai.project-id";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        // Respect explicit spring.ai.model.chat overrides (e.g., test or local stubs) before applying fallback.
        if (StringUtils.hasText(environment.getProperty(CHAT_MODEL_PROPERTY))) {
            return;
        }
        boolean hasApiKey = StringUtils.hasText(environment.getProperty(API_KEY_PROPERTY));
        boolean vertexEnabled = Boolean.parseBoolean(environment.getProperty(VERTEX_AI_PROPERTY, "false"))
                && StringUtils.hasText(environment.getProperty(PROJECT_ID_PROPERTY));

        // Disable Spring AI auto-config when neither API key nor Vertex AI is set so startup succeeds.
        if (!hasApiKey && !vertexEnabled) {
            // Add at lowest precedence so any application property or env var still takes priority.
            environment.getPropertySources().addLast(
                    new MapPropertySource("googleGenAiDisabledFallback", Map.of(CHAT_MODEL_PROPERTY, "none"))
            );
        }
    }

    @Override
    public int getOrder() {
        // Run last so ConfigData/profiles/env vars are loaded before checking GenAI credentials.
        return Ordered.LOWEST_PRECEDENCE;
    }
}
