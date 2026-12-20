package com.edu.exam.examsession.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GradingPolicy(
        MultipleChoiceGradingMode multipleChoiceMode,
        TrueFalseMultiGradingMode trueFalseMultiMode,
        DragAndDropGradingMode dragAndDropMode
) {
    public enum MultipleChoiceGradingMode {
        EXACT_MATCH,
        PARTIAL_PENALTY
    }

    public enum TrueFalseMultiGradingMode {
        MOET_2025,
        EQUAL_SPLIT
    }

    public enum DragAndDropGradingMode {
        EXACT_MATCH,
        PROPORTIONAL
    }

    public static GradingPolicy defaultPolicy() {
        return new GradingPolicy(
                MultipleChoiceGradingMode.EXACT_MATCH,
                TrueFalseMultiGradingMode.MOET_2025,
                DragAndDropGradingMode.EXACT_MATCH
        );
    }

    public MultipleChoiceGradingMode effectiveMultipleChoiceMode() {
        return multipleChoiceMode != null ? multipleChoiceMode : MultipleChoiceGradingMode.EXACT_MATCH;
    }

    public TrueFalseMultiGradingMode effectiveTrueFalseMultiMode() {
        return trueFalseMultiMode != null ? trueFalseMultiMode : TrueFalseMultiGradingMode.MOET_2025;
    }

    public DragAndDropGradingMode effectiveDragAndDropMode() {
        return dragAndDropMode != null ? dragAndDropMode : DragAndDropGradingMode.EXACT_MATCH;
    }
}
