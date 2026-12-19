package com.edu.exam.storage.provider;

import java.time.Duration;
import java.util.Optional;

/**
 * Cổng trừu tượng giao tiếp với Object Storage (độc lập với nhà cung cấp: MinIO, AWS S3, R2, GCS...).
 */
public interface ObjectStorageClient {

    String providerName();

    void ensureBucketExists(String bucket);

    StoredObjectMetadata putObject(PutObjectCommand command);

    DownloadedObject getObject(String bucket, String objectKey);

    Optional<StoredObjectMetadata> headObject(String bucket, String objectKey);

    void deleteObject(String bucket, String objectKey);

    PresignedUrlResult generatePresignedGetUrl(
            String bucket,
            String objectKey,
            Duration ttl,
            String responseContentDisposition,
            String responseContentType
    );

    default PresignedUrlResult generateInternalPresignedGetUrl(
            String bucket,
            String objectKey,
            Duration ttl,
            String responseContentDisposition,
            String responseContentType
    ) {
        return generatePresignedGetUrl(bucket, objectKey, ttl, responseContentDisposition, responseContentType);
    }

    PresignedUrlResult generatePresignedPutUrl(
            String bucket,
            String objectKey,
            String contentType,
            Duration ttl
    );
}
