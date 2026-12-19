package com.edu.exam.storage.provider;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.ContentStreamProvider;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Triển khai {@link ObjectStorageClient} chuẩn S3 bằng AWS SDK for Java v2,
 * hoạt động đồng nhất trên MinIO, AWS S3, Cloudflare R2 và các Object Store tương thích S3.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3", matchIfMissing = true)
public class S3ObjectStorageClient implements ObjectStorageClient {

    private static final String PROVIDER_NAME = "S3";

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Presigner internalS3Presigner;

    @Autowired
    public S3ObjectStorageClient(
            S3Client s3Client,
            S3Presigner s3Presigner,
            @Qualifier("internalS3Presigner") S3Presigner internalS3Presigner
    ) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.internalS3Presigner = internalS3Presigner;
    }

    S3ObjectStorageClient(S3Client s3Client, S3Presigner s3Presigner) {
        this(s3Client, s3Presigner, s3Presigner);
    }

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public void ensureBucketExists(String bucket) {
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException ex) {
            createBucketSafely(bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                createBucketSafely(bucket);
                return;
            }
            throw wrapStorageError("Failed to check bucket '" + bucket + "'", ex);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to check bucket '" + bucket + "'", ex);
        }
    }

    @Override
    public StoredObjectMetadata putObject(PutObjectCommand command) {
        try {
            PutObjectRequest.Builder requestBuilder = PutObjectRequest.builder()
                    .bucket(command.bucket())
                    .key(command.objectKey())
                    .contentType(command.contentType())
                    .contentLength(command.contentLength());

            if (!command.metadata().isEmpty()) {
                requestBuilder.metadata(command.metadata());
            }

            ContentStreamProvider streamProvider = () -> command.contentStreamSupplier().get();
            RequestBody requestBody = RequestBody.fromContentProvider(
                    streamProvider,
                    command.contentLength(),
                    command.contentType()
            );

            PutObjectResponse response = s3Client.putObject(requestBuilder.build(), requestBody);
            return new StoredObjectMetadata(
                    command.bucket(),
                    command.objectKey(),
                    stripQuotes(response.eTag()),
                    command.contentLength(),
                    command.contentType()
            );
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to upload object '" + command.objectKey() + "'", ex);
        }
    }

    @Override
    public DownloadedObject getObject(String bucket, String objectKey) {
        try {
            ResponseInputStream<GetObjectResponse> stream = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build()
            );
            GetObjectResponse response = stream.response();
            long contentLength = response.contentLength() != null ? response.contentLength() : -1L;
            return new DownloadedObject(
                    stream,
                    response.contentType(),
                    contentLength,
                    stripQuotes(response.eTag())
            );
        } catch (NoSuchKeyException ex) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND, "Stored object not found in storage", ex);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new AppException(ErrorCode.FILE_NOT_FOUND, "Stored object not found in storage", ex);
            }
            throw wrapStorageError("Failed to download object '" + objectKey + "'", ex);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to download object '" + objectKey + "'", ex);
        }
    }

    @Override
    public Optional<StoredObjectMetadata> headObject(String bucket, String objectKey) {
        try {
            HeadObjectResponse response = s3Client.headObject(
                    HeadObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build()
            );
            long contentLength = response.contentLength() != null ? response.contentLength() : 0L;
            return Optional.of(new StoredObjectMetadata(
                    bucket,
                    objectKey,
                    stripQuotes(response.eTag()),
                    contentLength,
                    response.contentType()
            ));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return Optional.empty();
            }
            throw wrapStorageError("Failed to inspect object '" + objectKey + "'", ex);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to inspect object '" + objectKey + "'", ex);
        }
    }

    @Override
    public void deleteObject(String bucket, String objectKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build());
        } catch (NoSuchKeyException ex) {
            log.debug("Object '{}' in bucket '{}' already absent during delete", objectKey, bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                log.debug("Object '{}' in bucket '{}' returned 404 during delete", objectKey, bucket);
                return;
            }
            throw wrapStorageError("Failed to delete object '" + objectKey + "'", ex);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to delete object '" + objectKey + "'", ex);
        }
    }

    @Override
    public PresignedUrlResult generatePresignedGetUrl(
            String bucket,
            String objectKey,
            Duration ttl,
            String responseContentDisposition,
            String responseContentType
    ) {
        return presignGetWith(s3Presigner, bucket, objectKey, ttl, responseContentDisposition, responseContentType);
    }

    @Override
    public PresignedUrlResult generateInternalPresignedGetUrl(
            String bucket,
            String objectKey,
            Duration ttl,
            String responseContentDisposition,
            String responseContentType
    ) {
        return presignGetWith(
                internalS3Presigner, bucket, objectKey, ttl, responseContentDisposition, responseContentType
        );
    }

    private PresignedUrlResult presignGetWith(
            S3Presigner presigner,
            String bucket,
            String objectKey,
            Duration ttl,
            String responseContentDisposition,
            String responseContentType
    ) {
        try {
            GetObjectRequest.Builder getBuilder = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey);

            if (responseContentDisposition != null && !responseContentDisposition.isBlank()) {
                getBuilder.responseContentDisposition(responseContentDisposition);
            }
            if (responseContentType != null && !responseContentType.isBlank()) {
                getBuilder.responseContentType(responseContentType);
            }

            PresignedGetObjectRequest presigned = presigner.presignGetObject(
                    GetObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .getObjectRequest(getBuilder.build())
                            .build()
            );

            return new PresignedUrlResult(presigned.url().toString(), presigned.expiration(), Map.of());
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to generate presigned download URL for '" + objectKey + "'", ex);
        }
    }

    @Override
    public PresignedUrlResult generatePresignedPutUrl(
            String bucket,
            String objectKey,
            String contentType,
            Duration ttl
    ) {
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(contentType)
                    .build();

            PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(
                    PutObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .putObjectRequest(putObjectRequest)
                            .build()
            );

            Map<String, String> requiredHeaders = new LinkedHashMap<>();
            if (contentType != null && !contentType.isBlank()) {
                requiredHeaders.put("Content-Type", contentType);
            }

            return new PresignedUrlResult(presigned.url().toString(), presigned.expiration(), requiredHeaders);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to generate presigned upload URL for '" + objectKey + "'", ex);
        }
    }

    private void createBucketSafely(String bucket) {
        try {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            log.info("Created object storage bucket '{}'", bucket);
        } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException ex) {
            log.debug("Bucket '{}' already exists (concurrent initialization)", bucket);
        } catch (SdkException ex) {
            throw wrapStorageError("Failed to create bucket '" + bucket + "'", ex);
        }
    }

    private AppException wrapStorageError(String message, Throwable cause) {
        log.error("{}: {}", message, cause.getMessage(), cause);
        return new AppException(ErrorCode.STORAGE_OPERATION_FAILED, message, cause);
    }

    private String stripQuotes(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }
}
