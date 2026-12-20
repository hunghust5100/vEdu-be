package com.edu.exam.examsession.dto;

import java.time.Instant;
import java.util.UUID;

public record ExamSessionAssigneeResponse(
        UUID id,
        UUID examSessionId,
        UUID userId,
        String username,
        String fullName,
        String email,
        int extraTimeMinutes,
        int extraAttempts,
        Instant assignedAt
) {
}
