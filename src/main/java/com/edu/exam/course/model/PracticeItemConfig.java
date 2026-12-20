package com.edu.exam.course.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Cấu hình luyện tập mặc định khi học sinh làm đề thi {@code PRACTICE_EXAM} bên trong bài học.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PracticeItemConfig(
        Integer durationMinutes,
        Boolean instantFeedback,
        Boolean shuffleQuestions,
        Boolean shuffleOptions
) {
}
