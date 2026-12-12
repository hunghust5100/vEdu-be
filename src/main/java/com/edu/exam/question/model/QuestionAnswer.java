package com.edu.exam.question.model;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.Map;

/**
 * Cấu trúc đáp án chuẩn theo từng loại câu hỏi (7 loại), lưu dưới dạng JSONB polymorphic (có thể {@code null}).
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = QuestionAnswer.SingleChoiceAnswer.class, name = "SINGLE_CHOICE"),
        @JsonSubTypes.Type(value = QuestionAnswer.MultipleChoiceAnswer.class, name = "MULTIPLE_CHOICE"),
        @JsonSubTypes.Type(value = QuestionAnswer.ShortAnswerAnswer.class, name = "SHORT_ANSWER"),
        @JsonSubTypes.Type(value = QuestionAnswer.EssayAnswer.class, name = "ESSAY"),
        @JsonSubTypes.Type(value = QuestionAnswer.TrueFalseAnswer.class, name = "TRUE_FALSE"),
        @JsonSubTypes.Type(value = QuestionAnswer.TrueFalseMultiAnswer.class, name = "TRUE_FALSE_MULTI"),
        @JsonSubTypes.Type(value = QuestionAnswer.DragAndDropAnswer.class, name = "DRAG_AND_DROP")
})
public sealed interface QuestionAnswer permits
        QuestionAnswer.SingleChoiceAnswer,
        QuestionAnswer.MultipleChoiceAnswer,
        QuestionAnswer.ShortAnswerAnswer,
        QuestionAnswer.EssayAnswer,
        QuestionAnswer.TrueFalseAnswer,
        QuestionAnswer.TrueFalseMultiAnswer,
        QuestionAnswer.DragAndDropAnswer {

    QuestionType questionType();

    record SingleChoiceAnswer(String key) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.SINGLE_CHOICE;
        }
    }

    record MultipleChoiceAnswer(List<String> keys) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.MULTIPLE_CHOICE;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ShortAnswerAnswer(
            String value,
            List<String> acceptable,
            String unit
    ) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.SHORT_ANSWER;
        }
    }

    record EssayAnswer(List<ContentBlock> content) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.ESSAY;
        }
    }

    record TrueFalseAnswer(Boolean value) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE;
        }
    }

    record TrueFalseMultiAnswer(Map<String, Boolean> values) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE_MULTI;
        }
    }

    record DragAndDropAnswer(Map<String, String> mappings) implements QuestionAnswer {
        @Override
        public QuestionType questionType() {
            return QuestionType.DRAG_AND_DROP;
        }
    }
}
