package com.edu.exam.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class CorsConfigTest {

    @Test
    void corsConfigurationSource_supportsExactAndWildcardOriginPatterns() {
        CorsConfig corsConfig = new CorsConfig();
        CorsConfigurationSource source = corsConfig.corsConfigurationSource(
                List.of(" https://app.20235100.site ", "", "   ", "https://*.vercel.app")
        );

        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/exams"));

        assertThat(config).isNotNull();
        assertThat(config.getAllowedOriginPatterns())
                .containsExactly("https://app.20235100.site", "https://*.vercel.app");
        assertThat(config.checkOrigin("https://app.20235100.site"))
                .isEqualTo("https://app.20235100.site");
        assertThat(config.checkOrigin("https://vedu-fe-abc123.vercel.app"))
                .isEqualTo("https://vedu-fe-abc123.vercel.app");
        assertThat(config.checkOrigin("https://evil.example.com")).isNull();
        assertThat(config.getAllowCredentials()).isTrue();
        assertThat(config.getAllowedMethods())
                .containsExactly("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    }
}
