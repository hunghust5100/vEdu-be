package com.edu.exam.storage.dto;

import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO phản hồi metadata của tệp tin (không tiết lộ thông tin nội bộ như bucket hoặc endpoint S3).
 */
public record FileResponse(
        UUID id,
        String originalFilename,
        String contentType,
        long sizeBytes,
        String checksumSha256,
        String etag,
        FileCategory category,
        FileVisibility visibility,
        FileStatus status,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt
) {
}
