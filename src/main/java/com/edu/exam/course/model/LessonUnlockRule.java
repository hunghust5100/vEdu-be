package com.edu.exam.course.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/**
 * Quy tắc mở khóa bài học tùy chọn (lưu JSONB trên {@code lessons.unlock_rule}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LessonUnlockRule(
        UUID previousLessonId,
        Instant openAt
) {
}
