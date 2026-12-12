package com.edu.exam.question.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Định nghĩa một chỗ khuyết trong câu hỏi kéo thả ({@code DRAG_AND_DROP}),
 * gắn với placeholder {@code [[blank:<key>]]} trong nội dung đề bài.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DragDropBlank(
        String key,
        String label,
        String hint
) {
}
