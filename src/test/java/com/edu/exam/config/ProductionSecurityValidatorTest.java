package com.edu.exam.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionSecurityValidatorTest {

    @Test
    void validate_skipsChecksWhenProdProfileIsNotActive() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");

        ProductionSecurityValidator validator = createValidator(
                env,
                ProductionSecurityValidator.DEFAULT_JWT_SECRET,
                ProductionSecurityValidator.DEFAULT_AI_CLIENT_API_KEY,
                ProductionSecurityValidator.DEFAULT_AI_WEBHOOK_SECRET,
                ProductionSecurityValidator.DEFAULT_S3_SECRET_KEY,
                true,
                true,
                "admin"
        );

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    @Test
    void validate_failsFastInProdWhenDefaultsArePresent() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        ProductionSecurityValidator validator = createValidator(
                env,
                ProductionSecurityValidator.DEFAULT_JWT_SECRET,
                ProductionSecurityValidator.DEFAULT_AI_CLIENT_API_KEY,
                ProductionSecurityValidator.DEFAULT_AI_WEBHOOK_SECRET,
                ProductionSecurityValidator.DEFAULT_S3_SECRET_KEY,
                true,
                true,
                "admin"
        );

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.jwt.secret")
                .hasMessageContaining("app.ai-service.api-key")
                .hasMessageContaining("app.ai-service.webhook-secret")
                .hasMessageContaining("app.storage.s3.secret-key")
                .hasMessageContaining("app.seed-demo-users.enabled")
                .hasMessageContaining("app.bootstrap-admin.password");
    }

    @Test
    void validate_passesInProdWhenAllSecretsOverriddenAndSeedDisabled() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        ProductionSecurityValidator validator = createValidator(
                env,
                "a-very-strong-production-jwt-secret-key-at-least-32-bytes",
                "prod-ai-api-key-987654321",
                "prod-ai-webhook-secret-987654321",
                "prod-s3-secret-key-987654321",
                false,
                false,
                ""
        );

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    private ProductionSecurityValidator createValidator(
            MockEnvironment env,
            String jwtSecret,
            String aiApiKey,
            String aiWebhookSecret,
            String s3SecretKey,
            boolean seedDemoUsers,
            boolean bootstrapAdmin,
            String bootstrapAdminPassword
    ) {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setSecret(jwtSecret);

        AiServiceProperties aiServiceProperties = new AiServiceProperties();
        aiServiceProperties.setApiKey(aiApiKey);
        aiServiceProperties.setWebhookSecret(aiWebhookSecret);

        StorageProperties storageProperties = new StorageProperties();
        storageProperties.getS3().setSecretKey(s3SecretKey);

        AdminBootstrapProperties adminBootstrapProperties = new AdminBootstrapProperties();
        adminBootstrapProperties.setEnabled(bootstrapAdmin);
        adminBootstrapProperties.setPassword(bootstrapAdminPassword);

        ProductionSecurityValidator validator = new ProductionSecurityValidator(
                env,
                jwtProperties,
                aiServiceProperties,
                storageProperties,
                adminBootstrapProperties
        );
        validator.setSeedDemoUsersEnabled(seedDemoUsers);
        return validator;
    }
}
