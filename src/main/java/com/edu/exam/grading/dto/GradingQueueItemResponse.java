package com.edu.exam.grading.dto;

import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record GradingQueueItemResponse(
        UUID attemptId,
        Long numericId,
        UUID examSessionId,
        String sessionTitle,
        UUID classroomId,
        UUID studentId,
        String studentUsername,
        String studentFullName,
        int attemptNumber,
        AttemptStatus status,
        AttemptGradingStatus gradingStatus,
        BigDecimal autoScore,
        BigDecimal manualScore,
        BigDecimal totalScore,
        BigDecimal maxScore,
        Instant submittedAt
) {
}
