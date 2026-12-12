package com.edu.exam.ocr.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

/**
 * Yêu cầu tạo tác vụ OCR từ một tệp PDF đã tải sẵn lên Object Storage ({@code sourceFileId}).
 */
public record CreateOcrJobRequest(
        @NotNull(message = "Source file ID is required")
        UUID sourceFileId,

        @Size(max = 64, message = "Config code must not exceed 64 characters")
        String configCode,

        @Size(max = 128, message = "Model name must not exceed 128 characters")
        String model,

        @Size(max = 32, message = "Thinking level must not exceed 32 characters")
        String thinking,

        Map<String, Object> extraConfig,

        Boolean sync,

        Boolean autoImport
) {
    public boolean isSync() {
        return Boolean.TRUE.equals(sync);
    }

    public boolean isAutoImport() {
        return Boolean.TRUE.equals(autoImport);
    }
}
