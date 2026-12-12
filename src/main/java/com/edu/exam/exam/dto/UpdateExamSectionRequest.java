package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.SourceReference;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Yêu cầu cập nhật tiêu đề, nhãn, giới thiệu đa phương tiện và điểm của một thành phần đề thi.
 */
public record UpdateExamSectionRequest(
        @Size(max = 120, message = "Section label must not exceed 120 characters")
        String label,

        @Size(max = 255, message = "Section title must not exceed 255 characters")
        String title,

        List<ContentBlock> introduction,

        @DecimalMin(value = "0.0", message = "Section points must be >= 0")
        BigDecimal points,

        SourceReference sourceMeta
) {
}
