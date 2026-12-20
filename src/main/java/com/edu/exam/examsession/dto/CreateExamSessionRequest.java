package com.edu.exam.examsession.dto;

import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record CreateExamSessionRequest(
        @NotNull(message = "examId is required")
        UUID examId,
        @NotBlank(message = "title is required")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,
        @Size(max = 4000, message = "description must not exceed 4000 characters")
        String description,
        @NotNull(message = "scopeType is required")
        ExamSessionScopeType scopeType,
        UUID classroomId,
        UUID courseId,
        UUID lessonId,
        Instant openAt,
        Instant closeAt,
        @NotNull(message = "durationMinutes is required")
        @Min(value = 1, message = "durationMinutes must be at least 1")
        @Max(value = 600, message = "durationMinutes must not exceed 600")
        Integer durationMinutes,
        @Min(value = 0, message = "lateGraceSeconds must be >= 0")
        @Max(value = 600, message = "lateGraceSeconds must not exceed 600")
        Integer lateGraceSeconds,
        @Min(value = 0, message = "maxAttempts must be >= 0 (0 means unlimited)")
        @Max(value = 100, message = "maxAttempts must not exceed 100")
        Integer maxAttempts,
        ScoreAggregationPolicy scoreAggregation,
        Boolean shuffleQuestions,
        Boolean shuffleOptions,
        @Size(max = 100, message = "accessPassword must not exceed 100 characters")
        String accessPassword,
        ResultVisibilityPolicy resultVisibilityPolicy,
        GradingPolicy gradingPolicy
) {
}
