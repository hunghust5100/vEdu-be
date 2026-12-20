package com.edu.exam.course.dto;

import com.edu.exam.course.entity.LessonStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateLessonStatusRequest(
        @NotNull(message = "status is required")
        LessonStatus status
) {
}
