package com.edu.exam.ocr.entity;

/**
 * Trạng thái thực thi của một tác vụ OCR đồng bộ hóa với {@code ai-service}.
 */
public enum OcrJobStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED;

    public static OcrJobStatus fromAiStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return QUEUED;
        }
        return switch (raw.trim().toLowerCase()) {
            case "queued", "pending" -> QUEUED;
            case "running", "processing" -> RUNNING;
            case "succeeded", "completed", "done" -> SUCCEEDED;
            case "failed", "error", "cancelled" -> FAILED;
            default -> QUEUED;
        };
    }
}
