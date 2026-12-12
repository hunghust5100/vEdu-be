package com.edu.exam.storage.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Phản hồi URL tải xuống ngắn hạn (Presigned GET URL) cho tệp tin.
 */
public record PresignDownloadResponse(
        UUID fileId,
        String filename,
        String contentType,
        long sizeBytes,
        String downloadUrl,
        Instant expiresAt
) {
}
