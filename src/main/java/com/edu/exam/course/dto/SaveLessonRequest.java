package com.edu.exam.course.dto;

import com.edu.exam.course.model.LessonUnlockRule;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveLessonRequest(
        @NotBlank(message = "Lesson title is required")
        @Size(max = 300, message = "Lesson title must not exceed 300 characters")
        String title,
        @Size(max = 4000, message = "Summary must not exceed 4000 characters")
        String summary,
        @Min(value = 1, message = "estimatedMinutes must be at least 1")
        Integer estimatedMinutes,
        LessonUnlockRule unlockRule
) {
}
