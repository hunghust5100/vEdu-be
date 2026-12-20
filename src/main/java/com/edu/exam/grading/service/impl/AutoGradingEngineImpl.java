package com.edu.exam.grading.service.impl;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.attempt.service.AttemptAutoGrader;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.GradingPolicy.DragAndDropGradingMode;
import com.edu.exam.examsession.model.GradingPolicy.MultipleChoiceGradingMode;
import com.edu.exam.examsession.model.GradingPolicy.TrueFalseMultiGradingMode;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Động cơ tự động chấm điểm cho 6/7 loại câu hỏi khớp tuyệt đối với {@link QuestionAnswer} sealed interface
 * (riêng {@code ESSAY} hoặc câu chưa có {@code answerKey} được chuyển sang {@code PENDING_MANUAL}).
 */
@Component
@RequiredArgsConstructor
public class AutoGradingEngineImpl implements AttemptAutoGrader {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal MOET_1_OF_4 = new BigDecimal("0.10");
    private static final BigDecimal MOET_2_OF_4 = new BigDecimal("0.25");
    private static final BigDecimal MOET_3_OF_4 = new BigDecimal("0.50");
    private static final BigDecimal MOET_4_OF_4 = BigDecimal.ONE;

    private final AttemptPaperBuilder paperBuilder;

    @Override
    public GradeItemResult gradeSingle(SnapshotQuestion question, StudentResponse response, GradingPolicy policy) {
        GradingPolicy effectivePolicy = policy != null ? policy : GradingPolicy.defaultPolicy();
        BigDecimal maxPoints = scale(question.maxPoints() != null ? question.maxPoints() : BigDecimal.ONE);
        QuestionAnswer key = question.answerKey();

        if (key == null || question.type() == com.edu.exam.question.entity.QuestionType.ESSAY) {
            return new GradeItemResult(null, null, AnswerGradingStatus.PENDING_MANUAL);
        }
        if (response == null) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }

        return switch (key) {
            case QuestionAnswer.SingleChoiceAnswer scKey -> gradeSingleChoice(scKey, response, maxPoints);
            case QuestionAnswer.TrueFalseAnswer tfKey -> gradeTrueFalse(tfKey, response, maxPoints);
            case QuestionAnswer.MultipleChoiceAnswer mcKey ->
                    gradeMultipleChoice(mcKey, response, maxPoints, effectivePolicy.effectiveMultipleChoiceMode());
            case QuestionAnswer.TrueFalseMultiAnswer tfmKey ->
                    gradeTrueFalseMulti(tfmKey, response, maxPoints, effectivePolicy.effectiveTrueFalseMultiMode());
            case QuestionAnswer.ShortAnswerAnswer saKey ->
                    gradeShortAnswer(saKey, question.payload(), response, maxPoints);
            case QuestionAnswer.DragAndDropAnswer ddKey ->
                    gradeDragAndDrop(ddKey, response, maxPoints, effectivePolicy.effectiveDragAndDropMode());
            case QuestionAnswer.EssayAnswer ignored ->
                    new GradeItemResult(null, null, AnswerGradingStatus.PENDING_MANUAL);
        };
    }

    @Override
    public AttemptGradeSummary gradeAttempt(ExamAttempt attempt, List<AttemptAnswer> answers, GradingPolicy policy) {
        Map<UUID, SnapshotQuestion> questionsById = paperBuilder.flattenQuestions(attempt.getPaperSnapshot()).stream()
                .collect(Collectors.toMap(SnapshotQuestion::questionId, Function.identity()));

        BigDecimal autoScore = ZERO;
        BigDecimal manualScore = ZERO;
        boolean hasPendingManual = false;

        for (AttemptAnswer ans : answers) {
            if (ans.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED && ans.getManualScore() != null) {
                manualScore = manualScore.add(ans.getManualScore());
                continue;
            }
            SnapshotQuestion sq = questionsById.get(ans.getQuestionId());
            if (sq == null) {
                continue;
            }
            GradeItemResult result = gradeSingle(sq, ans.getResponsePayload(), policy);
            ans.setAutoScore(result.earnedScore());
            ans.setFinalScore(result.earnedScore());
            ans.setCorrect(result.correct());
            ans.setGradingStatus(result.gradingStatus());

            if (result.gradingStatus() == AnswerGradingStatus.PENDING_MANUAL) {
                hasPendingManual = true;
            } else if (result.earnedScore() != null) {
                autoScore = autoScore.add(result.earnedScore());
            }
        }

        BigDecimal total = scale(autoScore.add(manualScore));
        return new AttemptGradeSummary(scale(autoScore), scale(manualScore), total, hasPendingManual);
    }

    private GradeItemResult gradeSingleChoice(
            QuestionAnswer.SingleChoiceAnswer key,
            StudentResponse response,
            BigDecimal maxPoints
    ) {
        if (!(response instanceof StudentResponse.SingleChoiceResponse scResp) || scResp.key() == null) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }
        boolean matched = normalizeKey(key.key()).equals(normalizeKey(scResp.key()));
        return new GradeItemResult(matched ? maxPoints : ZERO, matched, AnswerGradingStatus.AUTO_GRADED);
    }

    private GradeItemResult gradeTrueFalse(
            QuestionAnswer.TrueFalseAnswer key,
            StudentResponse response,
            BigDecimal maxPoints
    ) {
        if (!(response instanceof StudentResponse.TrueFalseResponse tfResp) || tfResp.value() == null || key.value() == null) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }
        boolean matched = key.value().equals(tfResp.value());
        return new GradeItemResult(matched ? maxPoints : ZERO, matched, AnswerGradingStatus.AUTO_GRADED);
    }

    private GradeItemResult gradeMultipleChoice(
            QuestionAnswer.MultipleChoiceAnswer key,
            StudentResponse response,
            BigDecimal maxPoints,
            MultipleChoiceGradingMode mode
    ) {
        if (!(response instanceof StudentResponse.MultipleChoiceResponse mcResp)
                || mcResp.keys() == null || mcResp.keys().isEmpty()
                || key.keys() == null || key.keys().isEmpty()) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }

        Set<String> expected = normalizeKeySet(key.keys());
        Set<String> actual = normalizeKeySet(mcResp.keys());
        if (expected.equals(actual)) {
            return new GradeItemResult(maxPoints, true, AnswerGradingStatus.AUTO_GRADED);
        }
        if (mode == MultipleChoiceGradingMode.PARTIAL_PENALTY) {
            int correctSelected = 0;
            int wrongSelected = 0;
            for (String k : actual) {
                if (expected.contains(k)) {
                    correctSelected++;
                } else {
                    wrongSelected++;
                }
            }
            int net = Math.max(0, correctSelected - wrongSelected);
            BigDecimal ratio = BigDecimal.valueOf(net)
                    .divide(BigDecimal.valueOf(expected.size()), 6, RoundingMode.HALF_UP);
            BigDecimal earned = scale(maxPoints.multiply(ratio));
            return new GradeItemResult(earned, false, AnswerGradingStatus.AUTO_GRADED);
        }
        return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
    }

    private GradeItemResult gradeTrueFalseMulti(
            QuestionAnswer.TrueFalseMultiAnswer key,
            StudentResponse response,
            BigDecimal maxPoints,
            TrueFalseMultiGradingMode mode
    ) {
        if (!(response instanceof StudentResponse.TrueFalseMultiResponse tfmResp)
                || tfmResp.values() == null || key.values() == null || key.values().isEmpty()) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }

        int total = key.values().size();
        int matchedCount = 0;
        for (Map.Entry<String, Boolean> entry : key.values().entrySet()) {
            Boolean studentVal = findIgnoreCase(tfmResp.values(), entry.getKey());
            if (entry.getValue() != null && entry.getValue().equals(studentVal)) {
                matchedCount++;
            }
        }
        boolean allCorrect = matchedCount == total;
        BigDecimal ratio;
        if (mode == TrueFalseMultiGradingMode.MOET_2025 && total == 4) {
            ratio = switch (matchedCount) {
                case 1 -> MOET_1_OF_4;
                case 2 -> MOET_2_OF_4;
                case 3 -> MOET_3_OF_4;
                case 4 -> MOET_4_OF_4;
                default -> BigDecimal.ZERO;
            };
        } else {
            ratio = BigDecimal.valueOf(matchedCount)
                    .divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
        }
        return new GradeItemResult(scale(maxPoints.multiply(ratio)), allCorrect, AnswerGradingStatus.AUTO_GRADED);
    }

    private GradeItemResult gradeShortAnswer(
            QuestionAnswer.ShortAnswerAnswer key,
            QuestionPayload payload,
            StudentResponse response,
            BigDecimal maxPoints
    ) {
        if (!(response instanceof StudentResponse.ShortAnswerResponse saResp) || saResp.value() == null) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }

        boolean trim = true;
        boolean caseSensitive = false;
        BigDecimal numericTolerance = null;
        if (payload instanceof QuestionPayload.ShortAnswerPayload saPayload) {
            if (Boolean.FALSE.equals(saPayload.trimWhitespace())) {
                trim = false;
            }
            if (Boolean.TRUE.equals(saPayload.caseSensitive())) {
                caseSensitive = true;
            }
            numericTolerance = saPayload.numericTolerance();
        }

        String studentVal = saResp.value();
        Set<String> candidates = new LinkedHashSet<>();
        if (key.value() != null) {
            candidates.add(key.value());
        }
        if (key.acceptable() != null) {
            candidates.addAll(key.acceptable());
        }

        for (String expected : candidates) {
            if (expected == null) {
                continue;
            }
            if (matchesShortAnswer(studentVal, expected, trim, caseSensitive, numericTolerance)) {
                return new GradeItemResult(maxPoints, true, AnswerGradingStatus.AUTO_GRADED);
            }
        }
        return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
    }

    private boolean matchesShortAnswer(
            String studentRaw,
            String expectedRaw,
            boolean trim,
            boolean caseSensitive,
            BigDecimal numericTolerance
    ) {
        String s = trim ? studentRaw.trim() : studentRaw;
        String e = trim ? expectedRaw.trim() : expectedRaw;
        if (caseSensitive ? s.equals(e) : s.equalsIgnoreCase(e)) {
            return true;
        }
        // Chuẩn hóa số thập phân dấu phẩy <-> dấu chấm
        BigDecimal sNum = tryParseDecimal(s);
        BigDecimal eNum = tryParseDecimal(e);
        if (sNum != null && eNum != null) {
            BigDecimal diff = sNum.subtract(eNum).abs();
            BigDecimal tol = numericTolerance != null ? numericTolerance.abs() : BigDecimal.ZERO;
            return diff.compareTo(tol) <= 0;
        }
        return false;
    }

    private GradeItemResult gradeDragAndDrop(
            QuestionAnswer.DragAndDropAnswer key,
            StudentResponse response,
            BigDecimal maxPoints,
            DragAndDropGradingMode mode
    ) {
        if (!(response instanceof StudentResponse.DragAndDropResponse ddResp)
                || ddResp.mappings() == null || key.mappings() == null || key.mappings().isEmpty()) {
            return new GradeItemResult(ZERO, false, AnswerGradingStatus.AUTO_GRADED);
        }
        int total = key.mappings().size();
        int matched = 0;
        for (Map.Entry<String, String> entry : key.mappings().entrySet()) {
            String studentChoice = findIgnoreCaseString(ddResp.mappings(), entry.getKey());
            if (entry.getValue() != null && studentChoice != null
                    && normalizeKey(entry.getValue()).equals(normalizeKey(studentChoice))) {
                matched++;
            }
        }
        boolean allCorrect = matched == total;
        if (mode == DragAndDropGradingMode.PROPORTIONAL) {
            BigDecimal ratio = BigDecimal.valueOf(matched)
                    .divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
            return new GradeItemResult(scale(maxPoints.multiply(ratio)), allCorrect, AnswerGradingStatus.AUTO_GRADED);
        }
        return new GradeItemResult(allCorrect ? maxPoints : ZERO, allCorrect, AnswerGradingStatus.AUTO_GRADED);
    }

    private BigDecimal tryParseDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().replace(',', '.').replaceAll("\\s+", "");
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String normalizeKey(String key) {
        return key == null ? "" : key.trim().toUpperCase(Locale.ROOT);
    }

    private Set<String> normalizeKeySet(List<String> keys) {
        return keys.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(this::normalizeKey)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Boolean findIgnoreCase(Map<String, Boolean> map, String targetKey) {
        String norm = normalizeKey(targetKey);
        for (Map.Entry<String, Boolean> entry : map.entrySet()) {
            if (normalizeKey(entry.getKey()).equals(norm)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String findIgnoreCaseString(Map<String, String> map, String targetKey) {
        String norm = normalizeKey(targetKey);
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (normalizeKey(entry.getKey()).equals(norm)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private BigDecimal scale(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP);
    }
}
