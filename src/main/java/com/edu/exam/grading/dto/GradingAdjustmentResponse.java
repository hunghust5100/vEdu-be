package com.edu.exam.grading.dto;

import com.edu.exam.attempt.model.RubricScoreItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GradingAdjustmentResponse(
        UUID id,
        UUID attemptId,
        UUID attemptAnswerId,
        BigDecimal previousScore,
        BigDecimal newScore,
        List<RubricScoreItem> rubricScores,
        String reason,
        UUID gradedBy,
        String gradedByName,
        Instant createdAt
) {
}
