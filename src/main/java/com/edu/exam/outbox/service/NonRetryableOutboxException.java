package com.edu.exam.outbox.service;

/**
 * Ngoại lệ đánh dấu sự kiện Outbox gặp lỗi không thể phục hồi bằng retry tự động (ví dụ HTTP 400/401/403/404/422).
 * {@link OutboxRelayService} sẽ chuyển thẳng sự kiện sang {@code DEAD} và gọi {@code onDeadLetter}.
 */
public class NonRetryableOutboxException extends RuntimeException {

    public NonRetryableOutboxException(String message) {
        super(message);
    }

    public NonRetryableOutboxException(String message, Throwable cause) {
        super(message, cause);
    }
}
