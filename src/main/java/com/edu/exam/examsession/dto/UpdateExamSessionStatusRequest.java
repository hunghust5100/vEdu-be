package com.edu.exam.examsession.dto;

import com.edu.exam.examsession.entity.ExamSessionStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateExamSessionStatusRequest(
        @NotNull(message = "status is required")
        ExamSessionStatus status
) {
}
