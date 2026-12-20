package com.edu.exam.examsession.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record AssignExamSessionUsersRequest(
        @NotEmpty(message = "assignees must not be empty")
        @Valid
        List<AssigneeEntry> assignees
) {
    public record AssigneeEntry(
            @NotNull(message = "userId is required")
            UUID userId,
            @Min(value = 0, message = "extraTimeMinutes must be >= 0")
            @Max(value = 300, message = "extraTimeMinutes must not exceed 300")
            Integer extraTimeMinutes,
            @Min(value = 0, message = "extraAttempts must be >= 0")
            @Max(value = 50, message = "extraAttempts must not exceed 50")
            Integer extraAttempts
    ) {
    }
}
