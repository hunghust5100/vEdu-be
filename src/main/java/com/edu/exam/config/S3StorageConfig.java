package com.edu.exam.config;

import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Khởi tạo bean {@link S3Client} (endpoint nội bộ) và {@link S3Presigner} (public-endpoint)
 * tương thích với MinIO, AWS S3, Cloudflare R2 và các Object Store chuẩn S3 khác.
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3", matchIfMissing = true)
public class S3StorageConfig {

    private final StorageProperties storageProperties;

    @Bean(destroyMethod = "close")
    public S3Client s3Client() {
        StorageProperties.S3Properties s3 = storageProperties.getS3();
        S3ClientBuilder builder = S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .region(Region.of(s3.getRegion().trim()))
                .credentialsProvider(resolveCredentialsProvider(s3))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s3.isPathStyleAccess())
                        .build())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);

        if (s3.getEndpoint() != null && !s3.getEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(s3.getEndpoint().trim()));
        }

        return builder.build();
    }

    @Primary
    @Bean(destroyMethod = "close")
    public S3Presigner s3Presigner() {
        StorageProperties.S3Properties s3 = storageProperties.getS3();
        return buildPresigner(s3, s3.resolvePublicEndpoint());
    }

    @Bean(name = "internalS3Presigner", destroyMethod = "close")
    public S3Presigner internalS3Presigner() {
        StorageProperties.S3Properties s3 = storageProperties.getS3();
        return buildPresigner(s3, s3.resolveInternalPresignEndpoint());
    }

    private S3Presigner buildPresigner(StorageProperties.S3Properties s3, String endpoint) {
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(s3.getRegion().trim()))
                .credentialsProvider(resolveCredentialsProvider(s3))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s3.isPathStyleAccess())
                        .build());

        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }

        return builder.build();
    }

    private AwsCredentialsProvider resolveCredentialsProvider(StorageProperties.S3Properties s3) {
        if (s3.getAccessKey() != null && !s3.getAccessKey().isBlank()
                && s3.getSecretKey() != null && !s3.getSecretKey().isBlank()) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(s3.getAccessKey().trim(), s3.getSecretKey().trim())
            );
        }
        return DefaultCredentialsProvider.create();
    }
}
