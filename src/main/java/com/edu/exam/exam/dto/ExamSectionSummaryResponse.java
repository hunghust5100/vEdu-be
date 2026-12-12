package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.SourceReference;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * DTO tóm tắt một thành phần ({@code ExamSection}) trong đề thi.
 */
public record ExamSectionSummaryResponse(
        UUID id,
        int orderIndex,
        String label,
        String title,
        List<ContentBlock> introduction,
        BigDecimal points,
        int itemCount,
        SourceReference sourceMeta
) {
}
