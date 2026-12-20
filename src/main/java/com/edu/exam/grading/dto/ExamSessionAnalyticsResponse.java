package com.edu.exam.grading.dto;

import com.edu.exam.question.entity.QuestionType;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ExamSessionAnalyticsResponse(
        UUID examSessionId,
        String sessionTitle,
        int totalAttempts,
        int gradedAttempts,
        BigDecimal maxPossibleScore,
        BigDecimal minScore,
        BigDecimal maxScore,
        BigDecimal averageScore,
        BigDecimal medianScore,
        List<ScoreBucket> histogram,
        List<QuestionItemStat> itemAnalysis
) {
    public record ScoreBucket(
            String label,
            long count
    ) {
    }

    public record QuestionItemStat(
            UUID questionId,
            int questionOrder,
            QuestionType questionType,
            UUID topicId,
            Integer difficultyLevel,
            BigDecimal maxPoints,
            long attemptCount,
            long correctCount,
            long blankCount,
            double correctRatePercent,
            double blankRatePercent,
            BigDecimal averageScore
    ) {
    }
}
