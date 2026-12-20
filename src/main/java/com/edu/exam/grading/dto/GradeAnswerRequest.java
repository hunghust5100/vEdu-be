package com.edu.exam.grading.dto;

import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.content.model.ContentBlock;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record GradeAnswerRequest(
        @NotNull(message = "score is required")
        @DecimalMin(value = "0.0", message = "score must be >= 0")
        BigDecimal score,
        List<RubricScoreItem> rubricScores,
        List<ContentBlock> teacherFeedback,
        @Size(max = 2000, message = "reason must not exceed 2000 characters")
        String reason
) {
}
