package com.edu.exam.attempt.model;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.List;
import java.util.Map;

/**
 * Câu trả lời của học sinh tương ứng chính xác 7 loại {@link QuestionType}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = StudentResponse.SingleChoiceResponse.class, name = "SINGLE_CHOICE"),
        @JsonSubTypes.Type(value = StudentResponse.MultipleChoiceResponse.class, name = "MULTIPLE_CHOICE"),
        @JsonSubTypes.Type(value = StudentResponse.ShortAnswerResponse.class, name = "SHORT_ANSWER"),
        @JsonSubTypes.Type(value = StudentResponse.EssayResponse.class, name = "ESSAY"),
        @JsonSubTypes.Type(value = StudentResponse.TrueFalseResponse.class, name = "TRUE_FALSE"),
        @JsonSubTypes.Type(value = StudentResponse.TrueFalseMultiResponse.class, name = "TRUE_FALSE_MULTI"),
        @JsonSubTypes.Type(value = StudentResponse.DragAndDropResponse.class, name = "DRAG_AND_DROP")
})
public sealed interface StudentResponse permits
        StudentResponse.SingleChoiceResponse,
        StudentResponse.MultipleChoiceResponse,
        StudentResponse.ShortAnswerResponse,
        StudentResponse.EssayResponse,
        StudentResponse.TrueFalseResponse,
        StudentResponse.TrueFalseMultiResponse,
        StudentResponse.DragAndDropResponse {

    QuestionType questionType();

    record SingleChoiceResponse(String key) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.SINGLE_CHOICE;
        }
    }

    record MultipleChoiceResponse(List<String> keys) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.MULTIPLE_CHOICE;
        }
    }

    record ShortAnswerResponse(String value) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.SHORT_ANSWER;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record EssayResponse(String text, List<ContentBlock> blocks) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.ESSAY;
        }
    }

    record TrueFalseResponse(Boolean value) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE;
        }
    }

    record TrueFalseMultiResponse(Map<String, Boolean> values) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.TRUE_FALSE_MULTI;
        }
    }

    record DragAndDropResponse(Map<String, String> mappings) implements StudentResponse {
        @Override
        public QuestionType questionType() {
            return QuestionType.DRAG_AND_DROP;
        }
    }
}
