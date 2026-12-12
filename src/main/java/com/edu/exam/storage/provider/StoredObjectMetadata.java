package com.edu.exam.storage.provider;

/**
 * Thông tin metadata vật lý của một đối tượng trên Object Storage.
 */
public record StoredObjectMetadata(
        String bucket,
        String objectKey,
        String etag,
        long contentLength,
        String contentType
) {
}
