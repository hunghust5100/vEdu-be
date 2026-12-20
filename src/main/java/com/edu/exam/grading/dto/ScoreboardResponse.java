package com.edu.exam.grading.dto;

import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScoreboardResponse(
        UUID examSessionId,
        String sessionTitle,
        ScoreAggregationPolicy scoreAggregation,
        BigDecimal maxScore,
        int totalParticipants,
        List<ScoreboardRow> rows
) {
    public record ScoreboardRow(
            UUID studentId,
            String username,
            String fullName,
            String email,
            int attemptCount,
            BigDecimal aggregatedScore,
            AttemptStatus latestStatus,
            AttemptGradingStatus latestGradingStatus,
            Instant lastSubmittedAt
    ) {
    }
}
