package com.edu.exam.comment.dto;

import com.edu.exam.content.model.ContentBlock;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Yêu cầu chỉnh sửa nội dung hoặc ảnh đính kèm của một bình luận.
 */
public record UpdateQuestionCommentRequest(
        @NotBlank(message = "Comment content must not be blank")
        @Size(max = 4000, message = "Comment content must not exceed 4000 characters")
        String content,

        List<ContentBlock> attachments
) {
}
