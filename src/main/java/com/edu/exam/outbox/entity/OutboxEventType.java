package com.edu.exam.outbox.entity;

/**
 * Danh mục các loại sự kiện Outbox được hỗ trợ bởi {@code OutboxRelayService}.
 */
public enum OutboxEventType {
    /** Gửi tác vụ OCR sang {@code ai-service} bất đồng bộ (kèm kiểm tra idempotency theo external_id khi retry). */
    OCR_JOB_DISPATCH,
    /** Xóa đối tượng vật lý trên Object Storage (MinIO/S3) sau khi bản ghi DB đã commit xóa. */
    STORAGE_DELETE_OBJECT
}
