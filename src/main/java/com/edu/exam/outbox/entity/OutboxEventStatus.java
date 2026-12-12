package com.edu.exam.outbox.entity;

/**
 * Vòng đời trạng thái của một bản ghi sự kiện trong Transactional Outbox.
 */
public enum OutboxEventStatus {
    PENDING,
    PROCESSING,
    PROCESSED,
    DEAD
}
