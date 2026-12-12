package com.edu.exam.storage.provider;

import java.io.InputStream;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Tham số đầu vào để tải một đối tượng lên Object Storage theo cơ chế streaming.
 */
public record PutObjectCommand(
        String bucket,
        String objectKey,
        String contentType,
        long contentLength,
        Supplier<InputStream> contentStreamSupplier,
        Map<String, String> metadata
) {
    public PutObjectCommand {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
