package com.edu.exam.classroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JoinClassroomRequest(
        @NotBlank(message = "joinCode is required")
        @Size(max = 16, message = "joinCode must not exceed 16 characters")
        String joinCode
) {
}
