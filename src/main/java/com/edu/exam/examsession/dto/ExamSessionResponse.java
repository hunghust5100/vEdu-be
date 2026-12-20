package com.edu.exam.examsession.dto;

import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ExamSessionResponse(
        UUID id,
        Long numericId,
        UUID examId,
        String title,
        String description,
        ExamSessionScopeType scopeType,
        UUID classroomId,
        UUID courseId,
        UUID lessonId,
        Instant openAt,
        Instant closeAt,
        int durationMinutes,
        int lateGraceSeconds,
        int maxAttempts,
        ScoreAggregationPolicy scoreAggregation,
        boolean shuffleQuestions,
        boolean shuffleOptions,
        boolean passwordRequired,
        ResultVisibilityPolicy resultVisibilityPolicy,
        GradingPolicy gradingPolicy,
        boolean hasSnapshot,
        int totalQuestions,
        BigDecimal totalPoints,
        ExamSessionStatus status,
        UUID ownerId,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
