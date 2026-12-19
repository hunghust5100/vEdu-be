package com.edu.exam.ocr.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Yêu cầu tạo tác vụ OCR từ một tệp PDF đã tải sẵn lên Object Storage ({@code sourceFileId}).
 * Chỉ cho phép chọn {@code configCode} công khai từ Client Service Catalog của {@code ai-service}.
 */
public record CreateOcrJobRequest(
        @NotNull(message = "Source file ID is required")
        UUID sourceFileId,

        @Size(max = 64, message = "Config code must not exceed 64 characters")
        String configCode,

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
