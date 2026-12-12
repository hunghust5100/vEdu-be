package com.edu.exam.config;

import java.net.http.HttpClient;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Khởi tạo {@link RestClient} chuyên biệt gọi nội bộ sang {@code ai-service} kèm header {@code X-API-Key}.
 */
@Configuration
@RequiredArgsConstructor
public class AiServiceClientConfig {

    private final AiServiceProperties properties;

    @Bean("aiServiceRestClient")
    public RestClient aiServiceRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(properties.getReadTimeoutSeconds()));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl().trim().replaceAll("/+$", ""))
                .requestFactory(requestFactory);

        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            builder.defaultHeader("X-API-Key", properties.getApiKey().trim());
        }

        return builder.build();
    }
}
