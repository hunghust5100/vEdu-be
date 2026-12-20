package com.edu.exam.grading.dto;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.content.model.ContentBlock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record QuestionGradingEntryResponse(
        UUID attemptId,
        UUID answerId,
        String studentDisplayLabel,
        UUID studentId,
        StudentResponse studentResponse,
        List<UUID> attachmentFileIds,
        BigDecimal maxPoints,
        BigDecimal finalScore,
        AnswerGradingStatus gradingStatus,
        List<ContentBlock> teacherFeedback,
        List<RubricScoreItem> rubricScores,
        Instant submittedAt
) {
}
