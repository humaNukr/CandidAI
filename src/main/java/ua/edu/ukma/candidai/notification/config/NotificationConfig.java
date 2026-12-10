package ua.edu.ukma.candidai.notification.config;

import java.net.http.HttpClient;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(NotificationProperties.class)
// Functionally redundant: common.config.ShedLockConfig already has @EnableScheduling, and Spring registers the
// scheduling post-processor only once however many times it is declared. Kept so the notification module
// (TelegramPollingService's @Scheduled polling) declares its own dependency on scheduling explicitly.
@EnableScheduling
@RequiredArgsConstructor
public class NotificationConfig {

    private final NotificationProperties properties;

    @Bean
    public RestClient restClient() {
        // Use Java HttpClient (HTTP/2 + proper idle socket handling) and explicit timeouts for Telegram API calls.
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.telegram().connectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(properties.telegram().readTimeoutMs()));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}
