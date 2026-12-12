package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.SourceReference;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Chi tiết đầy đủ một thành phần ({@code ExamSection}) kèm toàn bộ câu hỏi lẻ và nhóm câu hỏi theo đúng thứ tự.
 */
public record ExamSectionDetailResponse(
        UUID id,
        int orderIndex,
        String label,
        String title,
        List<ContentBlock> introduction,
        BigDecimal points,
        SourceReference sourceMeta,
        List<ExamSectionItemDetailResponse> items
) {
}
