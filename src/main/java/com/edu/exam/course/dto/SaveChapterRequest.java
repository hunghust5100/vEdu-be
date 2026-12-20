package com.edu.exam.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveChapterRequest(
        @NotBlank(message = "Chapter title is required")
        @Size(max = 300, message = "Chapter title must not exceed 300 characters")
        String title,
        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description
) {
}
