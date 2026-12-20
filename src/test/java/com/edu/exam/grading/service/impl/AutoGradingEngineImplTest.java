package com.edu.exam.grading.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.GradingPolicy.DragAndDropGradingMode;
import com.edu.exam.examsession.model.GradingPolicy.MultipleChoiceGradingMode;
import com.edu.exam.examsession.model.GradingPolicy.TrueFalseMultiGradingMode;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AutoGradingEngineImplTest {

    private final AutoGradingEngineImpl engine = new AutoGradingEngineImpl(new AttemptPaperBuilder());

    @Test
    void singleChoice_and_trueFalse_matchCaseInsensitive() {
        SnapshotQuestion sc = q(QuestionType.SINGLE_CHOICE, null, new QuestionAnswer.SingleChoiceAnswer("B"), "1.00");
        var scOk = engine.gradeSingle(sc, new StudentResponse.SingleChoiceResponse(" b "), null);
        assertThat(scOk.correct()).isTrue();
        assertThat(scOk.earnedScore()).isEqualByComparingTo("1.00");
        var scWrong = engine.gradeSingle(sc, new StudentResponse.SingleChoiceResponse("A"), null);
        assertThat(scWrong.correct()).isFalse();
        assertThat(scWrong.earnedScore()).isEqualByComparingTo("0.00");

        SnapshotQuestion tf = q(QuestionType.TRUE_FALSE, null, new QuestionAnswer.TrueFalseAnswer(true), "0.50");
        assertThat(engine.gradeSingle(tf, new StudentResponse.TrueFalseResponse(true), null).earnedScore())
                .isEqualByComparingTo("0.50");
        assertThat(engine.gradeSingle(tf, new StudentResponse.TrueFalseResponse(false), null).earnedScore())
                .isEqualByComparingTo("0.00");
    }

    @Test
    void multipleChoice_supportsExactMatchAndPartialPenalty() {
        SnapshotQuestion mc = q(QuestionType.MULTIPLE_CHOICE, null,
                new QuestionAnswer.MultipleChoiceAnswer(List.of("A", "C")), "2.00");

        var exactWrong = engine.gradeSingle(mc, new StudentResponse.MultipleChoiceResponse(List.of("A")),
                new GradingPolicy(MultipleChoiceGradingMode.EXACT_MATCH, null, null));
        assertThat(exactWrong.earnedScore()).isEqualByComparingTo("0.00");

        var partialOne = engine.gradeSingle(mc, new StudentResponse.MultipleChoiceResponse(List.of("A")),
                new GradingPolicy(MultipleChoiceGradingMode.PARTIAL_PENALTY, null, null));
        assertThat(partialOne.earnedScore()).isEqualByComparingTo("1.00");
        assertThat(partialOne.correct()).isFalse();

        var partialNetZero = engine.gradeSingle(mc, new StudentResponse.MultipleChoiceResponse(List.of("A", "B", "D")),
                new GradingPolicy(MultipleChoiceGradingMode.PARTIAL_PENALTY, null, null));
        assertThat(partialNetZero.earnedScore()).isEqualByComparingTo("0.00");
    }

    @Test
    void trueFalseMulti_supportsMoet2025AndEqualSplit() {
        SnapshotQuestion tfm = q(QuestionType.TRUE_FALSE_MULTI, null,
                new QuestionAnswer.TrueFalseMultiAnswer(Map.of("a", true, "b", false, "c", true, "d", false)),
                "1.00");
        var resp3of4 = new StudentResponse.TrueFalseMultiResponse(Map.of("a", true, "b", false, "c", true, "d", true));

        var moet = engine.gradeSingle(tfm, resp3of4,
                new GradingPolicy(null, TrueFalseMultiGradingMode.MOET_2025, null));
        assertThat(moet.earnedScore()).isEqualByComparingTo("0.50");
        assertThat(moet.correct()).isFalse();

        var equal = engine.gradeSingle(tfm, resp3of4,
                new GradingPolicy(null, TrueFalseMultiGradingMode.EQUAL_SPLIT, null));
        assertThat(equal.earnedScore()).isEqualByComparingTo("0.75");

        var resp1of4 = new StudentResponse.TrueFalseMultiResponse(Map.of("a", true, "b", true, "c", false, "d", true));
        assertThat(engine.gradeSingle(tfm, resp1of4,
                new GradingPolicy(null, TrueFalseMultiGradingMode.MOET_2025, null)).earnedScore())
                .isEqualByComparingTo("0.10");
    }

    @Test
    void shortAnswer_normalizesCommaDecimalAndToleranceAndAcceptable() {
        SnapshotQuestion sa = q(
                QuestionType.SHORT_ANSWER,
                new QuestionPayload.ShortAnswerPayload(false, true, new BigDecimal("0.05"), null),
                new QuestionAnswer.ShortAnswerAnswer("3.14", List.of("pi"), null),
                "1.00"
        );
        assertThat(engine.gradeSingle(sa, new StudentResponse.ShortAnswerResponse(" 3,12 "), null).correct()).isTrue();
        assertThat(engine.gradeSingle(sa, new StudentResponse.ShortAnswerResponse("PI"), null).correct()).isTrue();
        assertThat(engine.gradeSingle(sa, new StudentResponse.ShortAnswerResponse("3.50"), null).correct()).isFalse();
    }

    @Test
    void dragAndDrop_supportsExactAndProportional() {
        SnapshotQuestion dd = q(QuestionType.DRAG_AND_DROP, null,
                new QuestionAnswer.DragAndDropAnswer(Map.of("b1", "X", "b2", "Y")), "2.00");
        var half = new StudentResponse.DragAndDropResponse(Map.of("b1", "x", "b2", "Z"));

        assertThat(engine.gradeSingle(dd, half,
                new GradingPolicy(null, null, DragAndDropGradingMode.EXACT_MATCH)).earnedScore())
                .isEqualByComparingTo("0.00");
        assertThat(engine.gradeSingle(dd, half,
                new GradingPolicy(null, null, DragAndDropGradingMode.PROPORTIONAL)).earnedScore())
                .isEqualByComparingTo("1.00");
    }

    @Test
    void essayOrNullKey_goesToPendingManual() {
        SnapshotQuestion essay = q(QuestionType.ESSAY, null,
                new QuestionAnswer.EssayAnswer(List.of(new ContentBlock.TextBlock("Lời giải"))), "3.00");
        var essayRes = engine.gradeSingle(essay, new StudentResponse.EssayResponse("Bài làm", null), null);
        assertThat(essayRes.gradingStatus()).isEqualTo(AnswerGradingStatus.PENDING_MANUAL);
        assertThat(essayRes.earnedScore()).isNull();

        SnapshotQuestion noKey = q(QuestionType.SINGLE_CHOICE, null, null, "1.00");
        assertThat(engine.gradeSingle(noKey, new StudentResponse.SingleChoiceResponse("A"), null).gradingStatus())
                .isEqualTo(AnswerGradingStatus.PENDING_MANUAL);
    }

    private SnapshotQuestion q(QuestionType type, QuestionPayload payload, QuestionAnswer key, String pts) {
        return new SnapshotQuestion(
                UUID.randomUUID(), 1L, 1, type,
                List.of(new ContentBlock.TextBlock("Q")),
                payload, key, null, null, 2, new BigDecimal(pts)
        );
    }
}
