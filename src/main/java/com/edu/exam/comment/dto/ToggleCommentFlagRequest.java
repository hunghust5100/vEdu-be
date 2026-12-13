package com.edu.exam.comment.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Yêu cầu bật/tắt cờ trạng thái trên bình luận (ghim, đã giải đáp, câu trả lời chính thức).
 */
public record ToggleCommentFlagRequest(
        @NotNull(message = "Flag value is required")
        Boolean value
) {
}
