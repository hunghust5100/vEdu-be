package com.edu.exam.grading.dto;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GradingAttemptDetailResponse(
        UUID attemptId,
        Long numericId,
        UUID examSessionId,
        UUID examId,
        String examTitle,
        UUID studentId,
        String studentName,
        String studentEmail,
        int attemptNumber,
        AttemptStatus status,
        AttemptGradingStatus gradingStatus,
        BigDecimal autoScore,
        BigDecimal manualScore,
        BigDecimal totalScore,
        BigDecimal maxScore,
        Instant submittedAt,
        List<GradingAnswerItem> answers
) {
    public record GradingAnswerItem(
            UUID answerId,
            UUID questionId,
            int questionOrder,
            QuestionType questionType,
            List<ContentBlock> questionContent,
            QuestionPayload questionPayload,
            QuestionAnswer answerKey,
            List<ContentBlock> solution,
            StudentResponse studentResponse,
            List<UUID> attachmentFileIds,
            BigDecimal maxPoints,
            BigDecimal autoScore,
            BigDecimal manualScore,
            BigDecimal finalScore,
            Boolean correct,
            AnswerGradingStatus gradingStatus,
            List<ContentBlock> teacherFeedback,
            List<RubricScoreItem> rubricScores,
            UUID gradedBy,
            Instant gradedAt
    ) {
    }
}
