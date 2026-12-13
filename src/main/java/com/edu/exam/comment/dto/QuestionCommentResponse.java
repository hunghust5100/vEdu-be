package com.edu.exam.comment.dto;

import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.content.model.ContentBlock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết một bình luận hoặc luồng thắc mắc kèm các câu trả lời xem trước.
 */
public record QuestionCommentResponse(
        UUID id,
        UUID questionId,
        UUID parentId,
        CommentAuthorResponse author,
        String content,
        List<ContentBlock> attachments,
        boolean officialAnswer,
        boolean resolved,
        boolean pinned,
        int replyCount,
        List<QuestionCommentResponse> previewReplies,
        CommentStatus status,
        Instant editedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
