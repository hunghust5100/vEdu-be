package com.edu.exam.storage.dto;

import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu tạo Presigned PUT URL để client tải tệp tin trực tiếp lên Object Storage.
 */
public record PresignUploadRequest(
        @NotBlank(message = "Filename must not be blank")
        @Size(max = 255, message = "Filename must not exceed 255 characters")
        String filename,

        @NotBlank(message = "Content type must not be blank")
        @Size(max = 150, message = "Content type must not exceed 150 characters")
        String contentType,

        @NotNull(message = "Size in bytes is required")
        @Positive(message = "File size must be positive")
        Long sizeBytes,

        @NotNull(message = "File category is required")
        FileCategory category,

        FileVisibility visibility
) {
}
