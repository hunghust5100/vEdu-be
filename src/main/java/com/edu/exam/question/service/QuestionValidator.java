package com.edu.exam.question.service;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.DragDropBlank;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.security.UserPrincipal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Xác thực cấu trúc, đáp án, chỗ khuyết kéo thả và đính kèm đa phương tiện cho đủ 7 loại câu hỏi.
 */
@Component
@RequiredArgsConstructor
public class QuestionValidator {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");

    private final ContentBlockService contentBlockService;

    public record ValidatedQuestionData(
            List<ContentBlock> content,
            QuestionPayload payload,
            QuestionAnswer answer,
            List<ContentBlock> solution,
            List<String> tags,
            String plainText
    ) {
    }

    public ValidatedQuestionData validateAndNormalize(
            QuestionType type,
            List<ContentBlock> rawContent,
            QuestionPayload rawPayload,
            QuestionAnswer rawAnswer,
            List<ContentBlock> rawSolution,
            List<String> rawTags,
            UserPrincipal actor
    ) {
        if (type == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Question type is required");
        }

        Map<UUID, String> mediaCollector = new LinkedHashMap<>();
        List<ContentBlock> content = contentBlockService.normalizeAndCollectMedia(
                rawContent, true, "content", mediaCollector
        );
        List<ContentBlock> solution = rawSolution == null || rawSolution.isEmpty()
                ? null
                : contentBlockService.normalizeAndCollectMedia(rawSolution, false, "solution", mediaCollector);

        QuestionPayload effectivePayload = resolveDefaultPayloadIfAbsent(type, rawPayload);
        if (effectivePayload.questionType() != type) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_PAYLOAD,
                    String.format("Payload type '%s' does not match question type '%s'",
                            effectivePayload.questionType(), type)
            );
        }
        if (rawAnswer != null && rawAnswer.questionType() != type) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_ANSWER,
                    String.format("Answer type '%s' does not match question type '%s'",
                            rawAnswer.questionType(), type)
            );
        }

        QuestionPayload normalizedPayload = null;
        QuestionAnswer normalizedAnswer = null;

        switch (type) {
            case SINGLE_CHOICE -> {
                var sc = (QuestionPayload.SingleChoicePayload) effectivePayload;
                List<QuestionOption> options = validateOptions(sc.options(), 2, "payload.options", mediaCollector);
                normalizedPayload = new QuestionPayload.SingleChoicePayload(
                        options,
                        sc.shuffleOptions() != null ? sc.shuffleOptions() : Boolean.TRUE
                );
                normalizedAnswer = validateSingleChoiceAnswer((QuestionAnswer.SingleChoiceAnswer) rawAnswer, options);
            }
            case MULTIPLE_CHOICE -> {
                var mc = (QuestionPayload.MultipleChoicePayload) effectivePayload;
                List<QuestionOption> options = validateOptions(mc.options(), 2, "payload.options", mediaCollector);
                normalizedPayload = new QuestionPayload.MultipleChoicePayload(
                        options,
                        mc.shuffleOptions() != null ? mc.shuffleOptions() : Boolean.TRUE,
                        mc.partialCredit() != null ? mc.partialCredit() : Boolean.FALSE
                );
                normalizedAnswer = validateMultipleChoiceAnswer((QuestionAnswer.MultipleChoiceAnswer) rawAnswer, options);
            }
            case SHORT_ANSWER -> {
                var sa = (QuestionPayload.ShortAnswerPayload) effectivePayload;
                if (sa.numericTolerance() != null && sa.numericTolerance().compareTo(BigDecimal.ZERO) < 0) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, "numericTolerance must be >= 0");
                }
                normalizedPayload = new QuestionPayload.ShortAnswerPayload(
                        Boolean.TRUE.equals(sa.caseSensitive()),
                        sa.trimWhitespace() != null ? sa.trimWhitespace() : Boolean.TRUE,
                        sa.numericTolerance(),
                        trimToNull(sa.placeholder())
                );
                normalizedAnswer = validateShortAnswer((QuestionAnswer.ShortAnswerAnswer) rawAnswer);
            }
            case ESSAY -> {
                var essay = (QuestionPayload.EssayPayload) effectivePayload;
                normalizedPayload = validateEssayPayload(essay, mediaCollector);
                normalizedAnswer = validateEssayAnswer((QuestionAnswer.EssayAnswer) rawAnswer, mediaCollector);
            }
            case TRUE_FALSE -> {
                var tf = (QuestionPayload.TrueFalsePayload) effectivePayload;
                normalizedPayload = new QuestionPayload.TrueFalsePayload(
                        tf.trueLabel() != null && !tf.trueLabel().isBlank() ? tf.trueLabel().trim() : "Đúng",
                        tf.falseLabel() != null && !tf.falseLabel().isBlank() ? tf.falseLabel().trim() : "Sai"
                );
                normalizedAnswer = validateTrueFalseAnswer((QuestionAnswer.TrueFalseAnswer) rawAnswer);
            }
            case TRUE_FALSE_MULTI -> {
                var tfm = (QuestionPayload.TrueFalseMultiPayload) effectivePayload;
                List<QuestionOption> statements = validateOptions(
                        tfm.statements(), 1, "payload.statements", mediaCollector
                );
                normalizedPayload = new QuestionPayload.TrueFalseMultiPayload(statements);
                normalizedAnswer = validateTrueFalseMultiAnswer(
                        (QuestionAnswer.TrueFalseMultiAnswer) rawAnswer, statements
                );
            }
            case DRAG_AND_DROP -> {
                var dnd = (QuestionPayload.DragAndDropPayload) effectivePayload;
                normalizedPayload = validateDragAndDropPayload(dnd, content, mediaCollector);
                normalizedAnswer = validateDragAndDropAnswer(
                        (QuestionAnswer.DragAndDropAnswer) rawAnswer,
                        (QuestionPayload.DragAndDropPayload) normalizedPayload
                );
            }
        }

        contentBlockService.validateCollectedMedia(mediaCollector, actor);

        List<String> normalizedTags = normalizeTags(rawTags);
        String plainText = buildPlainText(content, normalizedPayload);

        return new ValidatedQuestionData(
                content,
                normalizedPayload,
                normalizedAnswer,
                solution,
                normalizedTags,
                plainText
        );
    }

    private QuestionPayload resolveDefaultPayloadIfAbsent(QuestionType type, QuestionPayload rawPayload) {
        if (rawPayload != null) {
            return rawPayload;
        }
        return switch (type) {
            case SHORT_ANSWER -> new QuestionPayload.ShortAnswerPayload(false, true, null, null);
            case ESSAY -> new QuestionPayload.EssayPayload(List.of(), List.of(), null);
            case TRUE_FALSE -> new QuestionPayload.TrueFalsePayload("Đúng", "Sai");
            default -> throw new AppException(
                    ErrorCode.QUESTION_INVALID_PAYLOAD,
                    "Payload is required for question type " + type
            );
        };
    }

    private List<QuestionOption> validateOptions(
            List<QuestionOption> rawOptions,
            int minItems,
            String fieldName,
            Map<UUID, String> mediaCollector
    ) {
        if (rawOptions == null || rawOptions.size() < minItems) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_PAYLOAD,
                    fieldName + " must contain at least " + minItems + " items"
            );
        }
        Set<String> seenKeys = new LinkedHashSet<>();
        List<QuestionOption> normalized = new ArrayList<>(rawOptions.size());
        for (int i = 0; i < rawOptions.size(); i++) {
            QuestionOption option = rawOptions.get(i);
            String optPath = fieldName + "[" + i + "]";
            if (option == null || option.key() == null || option.key().isBlank()) {
                throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, optPath + ".key must not be blank");
            }
            String key = option.key().trim();
            if (!seenKeys.add(key)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Duplicate option key '" + key + "' in " + fieldName
                );
            }
            List<ContentBlock> optContent = contentBlockService.normalizeAndCollectMedia(
                    option.content(), true, optPath + ".content", mediaCollector
            );
            normalized.add(new QuestionOption(key, optContent));
        }
        return normalized;
    }

    private QuestionAnswer.SingleChoiceAnswer validateSingleChoiceAnswer(
            QuestionAnswer.SingleChoiceAnswer answer,
            List<QuestionOption> options
    ) {
        if (answer == null) {
            return null;
        }
        if (answer.key() == null || answer.key().isBlank()) {
            throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "SINGLE_CHOICE answer.key must not be blank");
        }
        String key = answer.key().trim();
        boolean exists = options.stream().anyMatch(o -> o.key().equals(key));
        if (!exists) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_ANSWER,
                    "Answer key '" + key + "' does not exist in question options"
            );
        }
        return new QuestionAnswer.SingleChoiceAnswer(key);
    }

    private QuestionAnswer.MultipleChoiceAnswer validateMultipleChoiceAnswer(
            QuestionAnswer.MultipleChoiceAnswer answer,
            List<QuestionOption> options
    ) {
        if (answer == null) {
            return null;
        }
        if (answer.keys() == null || answer.keys().isEmpty()) {
            throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "MULTIPLE_CHOICE answer.keys must not be empty");
        }
        Set<String> optionKeys = new LinkedHashSet<>();
        options.forEach(o -> optionKeys.add(o.key()));

        Set<String> uniqueKeys = new LinkedHashSet<>();
        for (String rawKey : answer.keys()) {
            if (rawKey == null || rawKey.isBlank()) {
                throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "Answer keys must not contain blank values");
            }
            String key = rawKey.trim();
            if (!optionKeys.contains(key)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Answer key '" + key + "' does not exist in question options"
                );
            }
            if (!uniqueKeys.add(key)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Duplicate key '" + key + "' in MULTIPLE_CHOICE answer"
                );
            }
        }
        return new QuestionAnswer.MultipleChoiceAnswer(List.copyOf(uniqueKeys));
    }

    private QuestionAnswer.ShortAnswerAnswer validateShortAnswer(QuestionAnswer.ShortAnswerAnswer answer) {
        if (answer == null) {
            return null;
        }
        if (answer.value() == null || answer.value().isBlank()) {
            throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "SHORT_ANSWER answer.value must not be blank");
        }
        List<String> acceptable = answer.acceptable() == null
                ? List.of()
                : answer.acceptable().stream()
                        .filter(s -> s != null && !s.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();
        return new QuestionAnswer.ShortAnswerAnswer(answer.value().trim(), acceptable, trimToNull(answer.unit()));
    }

    private QuestionPayload.EssayPayload validateEssayPayload(
            QuestionPayload.EssayPayload essay,
            Map<UUID, String> mediaCollector
    ) {
        if (essay.maxWords() != null && essay.maxWords() <= 0) {
            throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, "Essay maxWords must be positive");
        }
        List<EssayPart> normalizedParts = new ArrayList<>();
        if (essay.parts() != null) {
            Set<String> seenLabels = new LinkedHashSet<>();
            for (int i = 0; i < essay.parts().size(); i++) {
                EssayPart part = essay.parts().get(i);
                String path = "payload.parts[" + i + "]";
                if (part == null || part.label() == null || part.label().isBlank()) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, path + ".label must not be blank");
                }
                String label = part.label().trim();
                if (!seenLabels.add(label)) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, "Duplicate essay part label '" + label + "'");
                }
                if (part.points() != null && part.points().compareTo(BigDecimal.ZERO) < 0) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, path + ".points must be >= 0");
                }
                List<ContentBlock> partContent = contentBlockService.normalizeAndCollectMedia(
                        part.content(), true, path + ".content", mediaCollector
                );
                List<ContentBlock> partAnswer = part.answer() == null || part.answer().isEmpty()
                        ? null
                        : contentBlockService.normalizeAndCollectMedia(part.answer(), false, path + ".answer", mediaCollector);
                List<ContentBlock> partSolution = part.solution() == null || part.solution().isEmpty()
                        ? null
                        : contentBlockService.normalizeAndCollectMedia(part.solution(), false, path + ".solution", mediaCollector);
                normalizedParts.add(new EssayPart(label, partContent, part.points(), partAnswer, partSolution, part.source()));
            }
        }

        List<EssayRubricItem> normalizedRubric = new ArrayList<>();
        if (essay.rubric() != null) {
            for (int i = 0; i < essay.rubric().size(); i++) {
                EssayRubricItem item = essay.rubric().get(i);
                String path = "payload.rubric[" + i + "]";
                if (item == null) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, path + " must not be null");
                }
                if (item.points() != null && item.points().compareTo(BigDecimal.ZERO) < 0) {
                    throw new AppException(ErrorCode.QUESTION_INVALID_PAYLOAD, path + ".points must be >= 0");
                }
                List<ContentBlock> criterion = contentBlockService.normalizeAndCollectMedia(
                        item.criterion(), true, path + ".criterion", mediaCollector
                );
                normalizedRubric.add(new EssayRubricItem(criterion, item.points()));
            }
        }

        return new QuestionPayload.EssayPayload(normalizedParts, normalizedRubric, essay.maxWords());
    }

    private QuestionAnswer.EssayAnswer validateEssayAnswer(
            QuestionAnswer.EssayAnswer answer,
            Map<UUID, String> mediaCollector
    ) {
        if (answer == null) {
            return null;
        }
        List<ContentBlock> normalizedContent = contentBlockService.normalizeAndCollectMedia(
                answer.content(), true, "answer.content", mediaCollector
        );
        return new QuestionAnswer.EssayAnswer(normalizedContent);
    }

    private QuestionAnswer.TrueFalseAnswer validateTrueFalseAnswer(QuestionAnswer.TrueFalseAnswer answer) {
        if (answer == null) {
            return null;
        }
        if (answer.value() == null) {
            throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "TRUE_FALSE answer.value is required");
        }
        return answer;
    }

    private QuestionAnswer.TrueFalseMultiAnswer validateTrueFalseMultiAnswer(
            QuestionAnswer.TrueFalseMultiAnswer answer,
            List<QuestionOption> statements
    ) {
        if (answer == null) {
            return null;
        }
        if (answer.values() == null || answer.values().isEmpty()) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_ANSWER,
                    "TRUE_FALSE_MULTI answer.values must not be empty"
            );
        }
        Set<String> statementKeys = new LinkedHashSet<>();
        statements.forEach(s -> statementKeys.add(s.key()));

        Map<String, Boolean> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> entry : answer.values().entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                throw new AppException(ErrorCode.QUESTION_INVALID_ANSWER, "Statement answer key must not be blank");
            }
            String key = entry.getKey().trim();
            if (!statementKeys.contains(key)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Answer statement key '" + key + "' does not exist in payload.statements"
                );
            }
            if (entry.getValue() == null) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Answer boolean value for statement '" + key + "' must not be null"
                );
            }
            normalized.put(key, entry.getValue());
        }
        return new QuestionAnswer.TrueFalseMultiAnswer(normalized);
    }

    private QuestionPayload.DragAndDropPayload validateDragAndDropPayload(
            QuestionPayload.DragAndDropPayload dnd,
            List<ContentBlock> content,
            Map<UUID, String> mediaCollector
    ) {
        if (dnd.blanks() == null || dnd.blanks().isEmpty()) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_PAYLOAD,
                    "DRAG_AND_DROP payload.blanks must contain at least one blank"
            );
        }

        Set<String> declaredBlankKeys = new LinkedHashSet<>();
        List<DragDropBlank> normalizedBlanks = new ArrayList<>(dnd.blanks().size());
        for (int i = 0; i < dnd.blanks().size(); i++) {
            DragDropBlank blank = dnd.blanks().get(i);
            if (blank == null || blank.key() == null || blank.key().isBlank()) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "payload.blanks[" + i + "].key must not be blank"
                );
            }
            String key = blank.key().trim();
            if (!KEY_PATTERN.matcher(key).matches()) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Blank key '" + key + "' must match [A-Za-z0-9_-]+"
                );
            }
            if (!declaredBlankKeys.add(key)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Duplicate blank key '" + key + "' in payload.blanks"
                );
            }
            normalizedBlanks.add(new DragDropBlank(key, trimToNull(blank.label()), trimToNull(blank.hint())));
        }

        List<QuestionOption> normalizedChoices = validateOptions(
                dnd.choices(), normalizedBlanks.size(), "payload.choices", mediaCollector
        );
        if (normalizedChoices.size() < normalizedBlanks.size()) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_PAYLOAD,
                    String.format(
                            "DRAG_AND_DROP choices count (%d) must be >= blanks count (%d)",
                            normalizedChoices.size(),
                            normalizedBlanks.size()
                    )
            );
        }

        List<String> placeholdersInContent = contentBlockService.extractBlankKeys(content);
        Set<String> seenPlaceholders = new LinkedHashSet<>();
        for (String placeholderKey : placeholdersInContent) {
            if (!declaredBlankKeys.contains(placeholderKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Placeholder [[blank:" + placeholderKey + "]] in content is not declared in payload.blanks"
                );
            }
            if (!seenPlaceholders.add(placeholderKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Duplicate placeholder [[blank:" + placeholderKey + "]] in question content"
                );
            }
        }
        for (String blankKey : declaredBlankKeys) {
            if (!seenPlaceholders.contains(blankKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_PAYLOAD,
                        "Declared blank '" + blankKey + "' is missing [[blank:" + blankKey + "]] placeholder in content"
                );
            }
        }

        return new QuestionPayload.DragAndDropPayload(
                normalizedBlanks,
                normalizedChoices,
                Boolean.TRUE.equals(dnd.allowReuseChoice())
        );
    }

    private QuestionAnswer.DragAndDropAnswer validateDragAndDropAnswer(
            QuestionAnswer.DragAndDropAnswer answer,
            QuestionPayload.DragAndDropPayload payload
    ) {
        if (answer == null) {
            return null;
        }
        if (answer.mappings() == null || answer.mappings().isEmpty()) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_ANSWER,
                    "DRAG_AND_DROP answer.mappings must not be empty"
            );
        }

        Set<String> blankKeys = new LinkedHashSet<>();
        payload.blanks().forEach(b -> blankKeys.add(b.key()));

        Set<String> choiceKeys = new LinkedHashSet<>();
        payload.choices().forEach(c -> choiceKeys.add(c.key()));

        boolean allowReuse = Boolean.TRUE.equals(payload.allowReuseChoice());
        Set<String> usedChoiceKeys = new LinkedHashSet<>();
        Map<String, String> normalizedMappings = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : answer.mappings().entrySet()) {
            String blankKey = entry.getKey() != null ? entry.getKey().trim() : "";
            String choiceKey = entry.getValue() != null ? entry.getValue().trim() : "";
            if (!blankKeys.contains(blankKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Blank key '" + blankKey + "' in answer.mappings does not exist in payload.blanks"
                );
            }
            if (!choiceKeys.contains(choiceKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Choice key '" + choiceKey + "' in answer.mappings does not exist in payload.choices"
                );
            }
            if (!allowReuse && !usedChoiceKeys.add(choiceKey)) {
                throw new AppException(
                        ErrorCode.QUESTION_INVALID_ANSWER,
                        "Choice key '" + choiceKey + "' cannot be mapped to multiple blanks when allowReuseChoice is false"
                );
            }
            normalizedMappings.put(blankKey, choiceKey);
        }

        if (normalizedMappings.size() != blankKeys.size()) {
            throw new AppException(
                    ErrorCode.QUESTION_INVALID_ANSWER,
                    "DRAG_AND_DROP answer.mappings must provide a valid choice for every declared blank"
            );
        }

        return new QuestionAnswer.DragAndDropAnswer(normalizedMappings);
    }

    private List<String> normalizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return List.of();
        }
        return rawTags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private String buildPlainText(List<ContentBlock> content, QuestionPayload payload) {
        StringBuilder sb = new StringBuilder(contentBlockService.extractPlainText(content));
        switch (payload) {
            case QuestionPayload.SingleChoicePayload sc -> appendOptionText(sb, sc.options());
            case QuestionPayload.MultipleChoicePayload mc -> appendOptionText(sb, mc.options());
            case QuestionPayload.TrueFalseMultiPayload tfm -> appendOptionText(sb, tfm.statements());
            case QuestionPayload.DragAndDropPayload dnd -> appendOptionText(sb, dnd.choices());
            case QuestionPayload.EssayPayload essay -> {
                if (essay.parts() != null) {
                    for (EssayPart part : essay.parts()) {
                        String text = contentBlockService.extractPlainText(part.content());
                        if (!text.isBlank()) {
                            sb.append(' ').append(text);
                        }
                    }
                }
            }
            case QuestionPayload.ShortAnswerPayload ignored -> {
            }
            case QuestionPayload.TrueFalsePayload ignored -> {
            }
        }
        String result = sb.toString().replaceAll("\\s+", " ").trim();
        return result.length() > 4000 ? result.substring(0, 4000) : result;
    }

    private void appendOptionText(StringBuilder sb, List<QuestionOption> options) {
        if (options == null) {
            return;
        }
        for (QuestionOption opt : options) {
            String text = contentBlockService.extractPlainText(opt.content());
            if (!text.isBlank()) {
                sb.append(' ').append(text);
            }
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
