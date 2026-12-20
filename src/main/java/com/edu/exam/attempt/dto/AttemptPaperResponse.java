package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.model.PracticeAttemptConfig;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionPayload;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO đề thi trả về cho học sinh khi đang làm bài — tuyệt đối không chứa {@code answer}, {@code solution}, hay {@code rubric}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AttemptPaperResponse(
        UUID id,
        Long numericId,
        AttemptMode mode,
        UUID examId,
        UUID examSessionId,
        String title,
        String subject,
        String grade,
        int attemptNumber,
        AttemptStatus status,
        Instant startedAt,
        Instant expiresAt,
        BigDecimal maxScore,
        int totalQuestions,
        List<ContentBlock> instructions,
        List<ContentBlock> closing,
        PracticeAttemptConfig practiceConfig,
        List<PaperSection> sections,
        List<SavedAnswerState> savedAnswers
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaperSection(
            UUID sectionId,
            int orderIndex,
            String label,
            String title,
            List<ContentBlock> introduction,
            BigDecimal points,
            List<PaperItem> items
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaperItem(
            UUID itemId,
            int orderIndex,
            String itemType,
            String displayNumber,
            String displayLabel,
            PaperQuestion question,
            PaperQuestionGroup questionGroup
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaperQuestionGroup(
            UUID groupId,
            Long numericId,
            String label,
            String title,
            List<ContentBlock> introduction,
            List<PaperQuestion> children
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaperQuestion(
            UUID questionId,
            Long numericId,
            int questionOrder,
            QuestionType type,
            List<ContentBlock> content,
            QuestionPayload payload,
            BigDecimal maxPoints
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SavedAnswerState(
            UUID questionId,
            StudentResponse response,
            List<UUID> attachmentFileIds,
            boolean flagged,
            Instant answeredAt
    ) {
    }
}
