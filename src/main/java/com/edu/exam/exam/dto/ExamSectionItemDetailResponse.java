package com.edu.exam.exam.dto;

import com.edu.exam.exam.entity.ExamSectionItemType;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Chi tiết một mục trong thành phần đề thi: câu hỏi lẻ ({@code question}) hoặc nhóm câu hỏi ({@code questionGroup}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExamSectionItemDetailResponse(
        UUID id,
        int orderIndex,
        ExamSectionItemType itemType,
        String displayNumber,
        String displayLabel,
        BigDecimal pointsOverride,
        QuestionResponse question,
        QuestionGroupResponse questionGroup
) {
}
