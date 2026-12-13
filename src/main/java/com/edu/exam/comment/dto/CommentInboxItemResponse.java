package com.edu.exam.comment.dto;

import com.edu.exam.content.model.ContentBlock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO mục thắc mắc trong Hộp thư hỏi đáp của Giáo viên / Quản trị viên.
 */
public record CommentInboxItemResponse(
        UUID id,
        UUID questionId,
        Long questionNumericId,
        String questionPreview,
        String topicFullPath,
        CommentAuthorResponse author,
        String content,
        List<ContentBlock> attachments,
        boolean resolved,
        boolean pinned,
        int replyCount,
        Instant createdAt,
        Instant updatedAt
) {
}
