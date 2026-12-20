package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AttemptSummaryResponse(
        UUID id,
        Long numericId,
        AttemptMode mode,
        UUID examId,
        UUID examSessionId,
        String examTitle,
        UUID classroomId,
        UUID courseId,
        UUID lessonId,
        int attemptNumber,
        AttemptStatus status,
        AttemptGradingStatus gradingStatus,
        BigDecimal totalScore,
        BigDecimal maxScore,
        Instant startedAt,
        Instant expiresAt,
        Instant submittedAt,
        Integer durationSeconds
) {
}
