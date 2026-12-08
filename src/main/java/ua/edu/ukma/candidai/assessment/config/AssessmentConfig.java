package ua.edu.ukma.candidai.assessment.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AssessmentConfig {

    private static final String DEFAULT_SYSTEM_PROMPT = """
            You are a senior technical recruiter and hiring manager conducting automated candidate screening.
            Evaluate candidates objectively against job requirements and always respond in the requested format.
            """;

    // Manual Client bean applies custom HTTP timeout when Spring AI auto-config leaves one absent.
    @Bean
    @ConditionalOnMissingBean(Client.class)
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "google-genai", matchIfMissing = true)
    @ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${spring.ai.google.genai.api-key:}')")
    public Client googleGenAiClient(
            @Value("${spring.ai.google.genai.api-key}") String apiKey,
            @Value("${candidai.ai.request-timeout-ms:15000}") int requestTimeoutMs
    ) {
        return Client.builder()
                .apiKey(apiKey)
                .httpOptions(HttpOptions.builder().timeout(requestTimeoutMs).build())
                .build();
    }

    // Stub ChatModel used when spring.ai.model.chat=none so services can trigger fallback handling.
    @Bean
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "none")
    public ChatModel unavailableChatModel() {
        return prompt -> {
            throw new IllegalStateException("Gemini API key is not configured. AI screening is unavailable.");
        };
    }

    @Bean
    public ChatClient screeningChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(DEFAULT_SYSTEM_PROMPT)
                .build();
    }
}
