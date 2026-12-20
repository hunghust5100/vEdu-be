package com.edu.exam.attempt.dto;

import jakarta.validation.constraints.Size;
import java.util.UUID;

public record StartSessionAttemptRequest(
        @Size(max = 100, message = "accessPassword must not exceed 100 characters")
        String accessPassword,
        UUID courseId,
        UUID lessonId
) {
}
