package com.edu.exam.outbox.dto;

/**
 * Thống kê số lượng bản ghi Outbox theo từng trạng thái phục vụ giám sát vận hành.
 */
public record OutboxStatsResponse(
        long pending,
        long processing,
        long processed,
        long dead
) {
}
