package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.model.StudentResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record SaveAttemptAnswersRequest(
        @NotEmpty(message = "answers must not be empty")
        @Valid
        List<AnswerEntry> answers
) {
    public record AnswerEntry(
            @NotNull(message = "questionId is required")
            UUID questionId,
            StudentResponse response,
            List<UUID> attachmentFileIds,
            Boolean flagged
    ) {
    }
}
