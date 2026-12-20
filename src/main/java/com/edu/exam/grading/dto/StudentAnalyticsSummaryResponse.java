package com.edu.exam.grading.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StudentAnalyticsSummaryResponse(
        UUID studentId,
        int totalCompletedAttempts,
        BigDecimal averageScorePercent,
        List<TopicAccuracyItem> byTopic,
        List<DifficultyAccuracyItem> byDifficulty,
        List<RecentAttemptPoint> recentTrend
) {
    public record TopicAccuracyItem(
            UUID topicId,
            String topicName,
            String fullPath,
            long totalQuestions,
            long correctQuestions,
            double accuracyPercent
    ) {
    }

    public record DifficultyAccuracyItem(
            int difficultyLevel,
            String label,
            long totalQuestions,
            long correctQuestions,
            double accuracyPercent
    ) {
    }

    public record RecentAttemptPoint(
            UUID attemptId,
            String title,
            BigDecimal totalScore,
            BigDecimal maxScore,
            double scorePercent,
            Instant submittedAt
    ) {
    }
}
