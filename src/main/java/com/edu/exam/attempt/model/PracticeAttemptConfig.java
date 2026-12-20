package com.edu.exam.attempt.model;

import com.edu.exam.examsession.model.GradingPolicy;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PracticeAttemptConfig(
        Integer durationMinutes,
        Boolean instantFeedback,
        Boolean shuffleQuestions,
        Boolean shuffleOptions,
        List<UUID> sectionIds,
        UUID retryWrongFromAttemptId,
        GradingPolicy gradingPolicy
) {
    public boolean effectiveInstantFeedback() {
        return Boolean.TRUE.equals(instantFeedback);
    }

    public boolean effectiveShuffleQuestions() {
        return Boolean.TRUE.equals(shuffleQuestions);
    }

    public boolean effectiveShuffleOptions() {
        return Boolean.TRUE.equals(shuffleOptions);
    }

    public GradingPolicy effectiveGradingPolicy() {
        return gradingPolicy != null ? gradingPolicy : GradingPolicy.defaultPolicy();
    }
}
