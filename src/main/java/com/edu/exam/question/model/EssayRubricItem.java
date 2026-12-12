package com.edu.exam.question.model;

import com.edu.exam.content.model.ContentBlock;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/**
 * Một tiêu chí chấm điểm trong biểu điểm ({@code rubric}) của câu hỏi tự luận.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EssayRubricItem(
        List<ContentBlock> criterion,
        BigDecimal points
) {
}
