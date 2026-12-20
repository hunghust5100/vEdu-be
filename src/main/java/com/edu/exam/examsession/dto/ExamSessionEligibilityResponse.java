package com.edu.exam.examsession.dto;

import java.time.Instant;
import java.util.UUID;

public record ExamSessionEligibilityResponse(
        UUID examSessionId,
        boolean eligible,
        String reason,
        boolean passwordRequired,
        int usedAttempts,
        int maxAllowedAttempts,
        Integer remainingAttempts,
        int effectiveDurationMinutes,
        Instant openAt,
        Instant closeAt,
        UUID resumableAttemptId
) {
}
