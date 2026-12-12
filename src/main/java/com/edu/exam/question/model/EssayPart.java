package com.edu.exam.question.model;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.SourceReference;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/**
 * Một ý nhỏ (a, b, c...) trong câu hỏi tự luận ({@code ESSAY}), tương thích {@code EssayPart} của exam.schema.json.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EssayPart(
        String label,
        List<ContentBlock> content,
        BigDecimal points,
        List<ContentBlock> answer,
        List<ContentBlock> solution,
        SourceReference source
) {
}
