package com.edu.exam.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateCourseRequest(
        @NotBlank(message = "Course title is required")
        @Size(max = 300, message = "Course title must not exceed 300 characters")
        String title,
        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,
        UUID coverFileId
) {
}
