package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu tạo đề thi mới (có thể chỉ tạo metadata khung HOẶC tạo đầy đủ nhiều thành phần với câu hỏi từ ngân hàng/mới inline).
 */
public record CreateExamRequest(
        @NotBlank(message = "Exam title must not be blank")
        @Size(max = 300, message = "Exam title must not exceed 300 characters")
        String title,

        @Size(max = 100, message = "Subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "Grade must not exceed 50 characters")
        String grade,

        @Size(max = 100, message = "Exam type must not exceed 100 characters")
        String examType,

        @Size(max = 60, message = "Exam code must not exceed 60 characters")
        String examCode,

        @Size(max = 50, message = "School year must not exceed 50 characters")
        String schoolYear,

        @Size(max = 255, message = "Organization must not exceed 255 characters")
        String organization,

        @Size(max = 16, message = "Language must not exceed 16 characters")
        String language,

        @Min(value = 1, message = "Duration minutes must be >= 1")
        Integer durationMinutes,

        @DecimalMin(value = "0.0", message = "Total points must be >= 0")
        BigDecimal totalPoints,

        List<ContentBlock> instructions,

        List<ContentBlock> closing,

        UUID sourceFileId,

        @Min(value = 1, message = "Source pages must be >= 1")
        Integer sourcePages,

        ContentVisibility visibility,

        List<@Valid CreateExamSectionRequest> sections
) {
}
