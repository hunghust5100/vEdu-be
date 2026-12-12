package com.edu.exam.storage.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Phản hồi thông tin Presigned PUT URL để client đẩy tệp trực tiếp lên S3/MinIO trước khi gọi confirm.
 */
public record PresignUploadResponse(
        UUID fileId,
        String uploadUrl,
        String method,
        Map<String, String> requiredHeaders,
        Instant expiresAt
) {
}
