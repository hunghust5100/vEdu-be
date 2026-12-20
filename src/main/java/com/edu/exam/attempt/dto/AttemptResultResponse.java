package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AttemptResultResponse(
        UUID id,
        Long numericId,
        AttemptMode mode,
        UUID examId,
        UUID examSessionId,
        String title,
        int attemptNumber,
        AttemptStatus status,
        AttemptGradingStatus gradingStatus,
        Instant startedAt,
        Instant submittedAt,
        Integer durationSeconds,
        boolean scoreVisible,
        BigDecimal autoScore,
        BigDecimal manualScore,
        BigDecimal totalScore,
        BigDecimal maxScore,
        List<ResultAnswerItem> answers
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ResultAnswerItem(
            UUID answerId,
            UUID questionId,
            int questionOrder,
            QuestionType questionType,
            StudentResponse studentResponse,
            List<UUID> attachmentFileIds,
            BigDecimal maxPoints,
            BigDecimal earnedScore,
            Boolean correct,
            AnswerGradingStatus gradingStatus,
            QuestionAnswer correctAnswer,
            List<ContentBlock> solution,
            List<ContentBlock> teacherFeedback,
            List<RubricScoreItem> rubricScores
    ) {
    }
}
