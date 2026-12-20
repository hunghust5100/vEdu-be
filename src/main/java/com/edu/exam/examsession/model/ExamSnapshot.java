package com.edu.exam.examsession.model;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ảnh chụp bất biến đề thi được chốt tại thời điểm {@code PUBLISH} kỳ thi (hoặc bắt đầu lượt luyện tập).
 * <p><b>Cảnh báo bảo mật:</b> {@link SnapshotQuestion#answerKey()}, {@link SnapshotQuestion#solution()} và
 * dữ liệu đáp án/rubric trong {@code EssayPayload} chỉ dùng server-side; phải đi qua {@code AttemptPaperSanitizer}
 * trước khi trả về cho học sinh đang thi.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExamSnapshot(
        UUID examId,
        Long examNumericId,
        String title,
        String subject,
        String grade,
        Integer durationMinutes,
        BigDecimal totalPoints,
        int totalQuestions,
        List<ContentBlock> instructions,
        List<ContentBlock> closing,
        List<SnapshotSection> sections,
        Instant snapshottedAt
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SnapshotSection(
            UUID sectionId,
            int orderIndex,
            String label,
            String title,
            List<ContentBlock> introduction,
            BigDecimal points,
            List<SnapshotItem> items
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SnapshotItem(
            UUID itemId,
            int orderIndex,
            String itemType,
            String displayNumber,
            String displayLabel,
            SnapshotQuestion question,
            SnapshotQuestionGroup questionGroup
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SnapshotQuestionGroup(
            UUID groupId,
            Long numericId,
            String label,
            String title,
            List<ContentBlock> introduction,
            List<SnapshotQuestion> children
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SnapshotQuestion(
            UUID questionId,
            Long numericId,
            int questionOrder,
            QuestionType type,
            List<ContentBlock> content,
            QuestionPayload payload,
            QuestionAnswer answerKey,
            List<ContentBlock> solution,
            UUID topicId,
            Integer difficultyLevel,
            BigDecimal maxPoints
    ) {
    }
}
