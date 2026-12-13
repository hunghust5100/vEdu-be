package com.edu.exam.comment.dto;

import com.edu.exam.content.model.ContentBlock;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu tạo mới bình luận thắc mắc hoặc câu trả lời trên câu hỏi (hỗ trợ đính kèm tối đa 5 ảnh).
 */
public record CreateQuestionCommentRequest(
        UUID parentId,

        @NotBlank(message = "Comment content must not be blank")
        @Size(max = 4000, message = "Comment content must not exceed 4000 characters")
        String content,

        List<ContentBlock> attachments,

        Boolean officialAnswer,

        Boolean markResolved
) {
}
