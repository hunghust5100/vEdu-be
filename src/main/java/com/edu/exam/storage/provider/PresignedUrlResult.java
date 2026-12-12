package com.edu.exam.storage.provider;

import java.time.Instant;
import java.util.Map;

/**
 * Kết quả sinh URL ký sẵn (Presigned GET / PUT) cùng thời điểm hết hạn và header bắt buộc.
 */
public record PresignedUrlResult(
        String url,
        Instant expiresAt,
        Map<String, String> requiredHeaders
) {
    public PresignedUrlResult {
        requiredHeaders = requiredHeaders == null ? Map.of() : Map.copyOf(requiredHeaders);
    }
}
