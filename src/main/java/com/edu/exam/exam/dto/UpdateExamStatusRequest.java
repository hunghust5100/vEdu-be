package com.edu.exam.exam.dto;

import com.edu.exam.exam.entity.ExamStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Yêu cầu chuyển trạng thái vòng đời đề thi ({@code DRAFT}, {@code PUBLISHED}, {@code ARCHIVED}).
 */
public record UpdateExamStatusRequest(
        @NotNull(message = "Exam status is required")
        ExamStatus status
) {
}
