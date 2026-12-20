package com.edu.exam.attempt.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.ObjectMapper;

class AttemptPaperSanitizerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ContentBlockService contentBlockService = Mockito.mock(ContentBlockService.class);
    private final AttemptPaperSanitizer sanitizer = new AttemptPaperSanitizer(contentBlockService);

    @Test
    void toSanitizedPaper_stripsAllAnswersSolutionsAndEssayRubrics() {
        EssayPart partWithSecret = new EssayPart(
                "a",
                List.of(new ContentBlock.TextBlock("Chứng minh mệnh đề")),
                new BigDecimal("2.00"),
                List.of(new ContentBlock.TextBlock("SECRET_PART_ANSWER")),
                List.of(new ContentBlock.TextBlock("SECRET_PART_SOLUTION")),
                null
        );
        QuestionPayload.EssayPayload essayPayload = new QuestionPayload.EssayPayload(
                List.of(partWithSecret),
                List.of(new EssayRubricItem(List.of(new ContentBlock.TextBlock("SECRET_RUBRIC_CRITERION")), BigDecimal.ONE)),
                500
        );
        SnapshotQuestion essayQ = new SnapshotQuestion(
                UUID.randomUUID(), 1L, 1, QuestionType.ESSAY,
                List.of(new ContentBlock.TextBlock("Đề bài tự luận")),
                essayPayload,
                new QuestionAnswer.EssayAnswer(List.of(new ContentBlock.TextBlock("SECRET_ESSAY_ANSWER"))),
                List.of(new ContentBlock.TextBlock("SECRET_ESSAY_SOLUTION")),
                null, 3, new BigDecimal("3.00")
        );
        ExamSnapshot snap = new ExamSnapshot(
                UUID.randomUUID(), 1L, "Đề thi bảo mật", "Toán", "12", 45, new BigDecimal("3.00"), 1,
                null, null,
                List.of(new SnapshotSection(UUID.randomUUID(), 0, "Phần I", "Tự luận", null, new BigDecimal("3.00"),
                        List.of(new SnapshotItem(UUID.randomUUID(), 0, "QUESTION", "1", null, essayQ, null)))),
                Instant.now()
        );
        ExamAttempt attempt = ExamAttempt.builder()
                .numericId(1L).mode(AttemptMode.EXAM_SESSION).examId(snap.examId())
                .status(AttemptStatus.IN_PROGRESS).startedAt(Instant.now())
                .paperSnapshot(snap).maxScore(new BigDecimal("3.00")).build();
        attempt.setId(UUID.randomUUID());

        var paper = sanitizer.toSanitizedPaper(attempt, List.of());
        String json = objectMapper.writeValueAsString(paper);

        assertThat(json).contains("Đề bài tự luận");
        assertThat(json).contains("Chứng minh mệnh đề");
        assertThat(json).doesNotContain("SECRET_PART_ANSWER");
        assertThat(json).doesNotContain("SECRET_PART_SOLUTION");
        assertThat(json).doesNotContain("SECRET_RUBRIC_CRITERION");
        assertThat(json).doesNotContain("SECRET_ESSAY_ANSWER");
        assertThat(json).doesNotContain("SECRET_ESSAY_SOLUTION");
    }
}
