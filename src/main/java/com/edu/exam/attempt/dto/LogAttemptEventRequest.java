package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.entity.AttemptEventType;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record LogAttemptEventRequest(
        @NotNull(message = "eventType is required")
        AttemptEventType eventType,
        Map<String, Object> metadata
) {
}
