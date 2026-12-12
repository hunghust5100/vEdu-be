package com.edu.exam.question.model;

import com.edu.exam.question.entity.QuestionType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.math.BigDecimal;
import java.util.List;

/**
 * Cấu trúc dữ liệu đặc thù theo từng loại câu hỏi (7 loại), lưu dưới dạng JSONB polymorphic.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = QuestionPayload.SingleChoicePayload.class, name = "SINGLE_CHOICE"),
        @JsonSubTypes.Type(value = QuestionPayload.MultipleChoicePayload.class, name = "MULTIPLE_CHOICE"),
        @JsonSubTypes.Type(value = QuestionPayload.ShortAnswerPayload.class, name = "SHORT_ANSWER"),
        @JsonSubTypes.Type(value = QuestionPayload.EssayPayload.class, name = "ESSAY"),
        @JsonSubTypes.Type(value = QuestionPayload.TrueFalsePayload.class, name = "TRUE_FALSE"),
        @JsonSubTypes.Type(value = QuestionPayload.TrueFalseMultiPayload.class, name = "TRUE_FALSE_MULTI"),
        @JsonSubTypes.Type(value = QuestionPayload.DragAndDropPayload.class, name = "DRAG_AND_DROP")
})
public sealed interface QuestionPayload permits
        QuestionPayload.SingleChoicePayload,
        QuestionPayload.MultipleChoicePayload,
        QuestionPayload.ShortAnswerPayload,
        QuestionPayload.EssayPayload,
        QuestionPayload.TrueFalsePayload,
        QuestionPayload.TrueFalseMultiPayload,
        QuestionPayload.DragAndDropPayload {

    QuestionType questionType();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record SingleChoicePayload(
            List<QuestionOption> options,
            Boolean shuffleOptions
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.SINGLE_CHOICE;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MultipleChoicePayload(
            List<QuestionOption> options,
            Boolean shuffleOptions,
            Boolean partialCredit
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.MULTIPLE_CHOICE;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ShortAnswerPayload(
            Boolean caseSensitive,
            Boolean trimWhitespace,
            BigDecimal numericTolerance,
            String placeholder
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.SHORT_ANSWER;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record EssayPayload(
            List<EssayPart> parts,
            List<EssayRubricItem> rubric,
            Integer maxWords
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.ESSAY;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TrueFalsePayload(
            String trueLabel,
            String falseLabel
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TrueFalseMultiPayload(
            List<QuestionOption> statements
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE_MULTI;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record DragAndDropPayload(
            List<DragDropBlank> blanks,
            List<QuestionOption> choices,
            Boolean allowReuseChoice
    ) implements QuestionPayload {
        @Override
        public QuestionType questionType() {
            return QuestionType.DRAG_AND_DROP;
        }
    }
}
