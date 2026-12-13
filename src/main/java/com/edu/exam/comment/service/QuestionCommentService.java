package com.edu.exam.comment.service;

import com.edu.exam.comment.dto.CommentInboxItemResponse;
import com.edu.exam.comment.dto.CreateQuestionCommentRequest;
import com.edu.exam.comment.dto.QuestionCommentResponse;
import com.edu.exam.comment.dto.ToggleCommentFlagRequest;
import com.edu.exam.comment.dto.UpdateQuestionCommentRequest;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng dịch vụ hỏi đáp / bình luận trên từng câu hỏi và Hộp thư thắc mắc của Giáo viên.
 */
public interface QuestionCommentService {

    QuestionCommentResponse createComment(
            UUID questionId,
            CreateQuestionCommentRequest request,
            UserPrincipal actor
    );

    PageResponse<QuestionCommentResponse> listQuestionComments(
            UUID questionId,
            Boolean resolved,
            Boolean onlyOfficial,
            int previewReplyLimit,
            Pageable pageable,
            UserPrincipal actor
    );

    PageResponse<QuestionCommentResponse> listCommentReplies(
            UUID questionId,
            UUID commentId,
            Pageable pageable,
            UserPrincipal actor
    );

    QuestionCommentResponse updateComment(
            UUID questionId,
            UUID commentId,
            UpdateQuestionCommentRequest request,
            UserPrincipal actor
    );

    void deleteComment(UUID questionId, UUID commentId, UserPrincipal actor);

    QuestionCommentResponse togglePin(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    );

    QuestionCommentResponse toggleResolve(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    );

    QuestionCommentResponse toggleOfficial(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    );

    PageResponse<CommentInboxItemResponse> listInbox(
            Boolean resolved,
            UUID questionId,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );
}
