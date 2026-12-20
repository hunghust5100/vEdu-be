package com.edu.exam.examsession.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResultVisibilityPolicy(
        ResultVisibilityWhen when,
        Boolean showScore,
        Boolean showCorrectness,
        Boolean showCorrectAnswer,
        Boolean showSolution
) {
    public static ResultVisibilityPolicy defaultPolicy() {
        return new ResultVisibilityPolicy(ResultVisibilityWhen.AFTER_GRADED, true, false, false, false);
    }

    public ResultVisibilityWhen effectiveWhen() {
        return when != null ? when : ResultVisibilityWhen.AFTER_GRADED;
    }

    public boolean effectiveShowScore() {
        return showScore == null || showScore;
    }

    public boolean effectiveShowCorrectness() {
        return Boolean.TRUE.equals(showCorrectness);
    }

    public boolean effectiveShowCorrectAnswer() {
        return Boolean.TRUE.equals(showCorrectAnswer);
    }

    public boolean effectiveShowSolution() {
        return Boolean.TRUE.equals(showSolution);
    }
}
