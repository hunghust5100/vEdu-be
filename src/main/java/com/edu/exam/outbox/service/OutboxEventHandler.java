package com.edu.exam.outbox.service;

import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventType;

/**
 * Hợp đồng mở rộng (plug-in) cho từng loại sự kiện Outbox.
 * Hàm {@link #handle(OutboxEvent)} được gọi NGOÀI transaction DB để không giữ kết nối pool khi gọi mạng/S3.
 */
public interface OutboxEventHandler {

    OutboxEventType supportedEventType();

    void handle(OutboxEvent event);

    /**
     * Hook tùy chọn chạy NGOÀI transaction DB khi sự kiện bị chuyển sang {@code DEAD}
     * (do lỗi không thể retry hoặc đã cạn {@code maxRetries}).
     */
    default void onDeadLetter(OutboxEvent event, String reason) {
    }
}
