package com.edu.exam.course.dto;

import com.edu.exam.course.entity.CourseStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateCourseStatusRequest(
        @NotNull(message = "status is required")
        CourseStatus status
) {
}
