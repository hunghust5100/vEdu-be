package com.edu.exam.comment.controller;

import com.edu.exam.comment.dto.CreateQuestionCommentRequest;
import com.edu.exam.comment.dto.QuestionCommentResponse;
import com.edu.exam.comment.dto.ToggleCommentFlagRequest;
import com.edu.exam.comment.dto.UpdateQuestionCommentRequest;
import com.edu.exam.comment.service.QuestionCommentService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý luồng hỏi đáp / bình luận trên từng câu hỏi (Học sinh & Giáo viên).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/questions/{questionId}/comments")
@RequiredArgsConstructor
@Tag(name = "Question Comments", description = "Hỏi đáp và bình luận trên từng câu hỏi (hỗ trợ đính kèm ảnh)")
public class QuestionCommentController {

    private final QuestionCommentService questionCommentService;

    @GetMapping
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_READ')")
    @Operation(summary = "Lấy danh sách thắc mắc gốc trên câu hỏi (ghim lên đầu, kèm câu trả lời xem trước)")
    public ResponseEntity<ApiResponse<PageResponse<QuestionCommentResponse>>> listQuestionComments(
            @PathVariable UUID questionId,
            @RequestParam(required = false) Boolean resolved,
            @RequestParam(required = false) Boolean onlyOfficial,
            @RequestParam(defaultValue = "3") int previewReplyLimit,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortDir);
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.listQuestionComments(
                        questionId, resolved, onlyOfficial, previewReplyLimit, pageable, principal
                )
        ));
    }

    @GetMapping("/{commentId}/replies")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_READ')")
    @Operation(summary = "Lấy toàn bộ câu trả lời trong một luồng thắc mắc (cũ -> mới)")
    public ResponseEntity<ApiResponse<PageResponse<QuestionCommentResponse>>> listCommentReplies(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, AppConstants.MAX_SIZE),
                Sort.by(Sort.Direction.ASC, "createdAt")
        );
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.listCommentReplies(questionId, commentId, pageable, principal)
        ));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_CREATE')")
    @Operation(summary = "Gửi thắc mắc mới hoặc trả lời bình luận trên câu hỏi (hỗ trợ tối đa 5 ảnh đính kèm)")
    public ResponseEntity<ApiResponse<QuestionCommentResponse>> createComment(
            @PathVariable UUID questionId,
            @Valid @RequestBody CreateQuestionCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionCommentResponse response = questionCommentService.createComment(questionId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Comment created successfully"));
    }

    @PutMapping("/{commentId}")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_CREATE')")
    @Operation(summary = "Chỉnh sửa nội dung hoặc ảnh đính kèm của bình luận (chỉ tác giả hoặc ADMIN)")
    public ResponseEntity<ApiResponse<QuestionCommentResponse>> updateComment(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @Valid @RequestBody UpdateQuestionCommentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.updateComment(questionId, commentId, request, principal),
                "Comment updated successfully"
        ));
    }

    @DeleteMapping("/{commentId}")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_CREATE')")
    @Operation(summary = "Xóa mềm bình luận (tác giả, chủ sở hữu câu hỏi hoặc ADMIN)")
    public ResponseEntity<ApiResponse<Void>> deleteComment(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        questionCommentService.deleteComment(questionId, commentId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Comment deleted successfully"));
    }

    @PatchMapping("/{commentId}/pin")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_MODERATE')")
    @Operation(summary = "Ghim hoặc bỏ ghim thắc mắc tiêu biểu (chủ sở hữu câu hỏi / ADMIN)")
    public ResponseEntity<ApiResponse<QuestionCommentResponse>> togglePin(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @Valid @RequestBody ToggleCommentFlagRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.togglePin(questionId, commentId, request, principal),
                "Comment pin status updated"
        ));
    }

    @PatchMapping("/{commentId}/resolve")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_CREATE')")
    @Operation(summary = "Đánh dấu luồng thắc mắc đã giải đáp hoặc mở lại (tác giả thắc mắc / Giáo viên / ADMIN)")
    public ResponseEntity<ApiResponse<QuestionCommentResponse>> toggleResolve(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @Valid @RequestBody ToggleCommentFlagRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.toggleResolve(questionId, commentId, request, principal),
                "Comment resolved status updated"
        ));
    }

    @PatchMapping("/{commentId}/official")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_MODERATE')")
    @Operation(summary = "Đánh dấu hoặc bỏ đánh dấu câu trả lời chính thức của Giáo viên / ADMIN")
    public ResponseEntity<ApiResponse<QuestionCommentResponse>> toggleOfficial(
            @PathVariable UUID questionId,
            @PathVariable UUID commentId,
            @Valid @RequestBody ToggleCommentFlagRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.toggleOfficial(questionId, commentId, request, principal),
                "Official answer status updated"
        ));
    }

    private Pageable buildPageable(int page, int size, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);
        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortDir value: '" + sortDir + "'");
        }
        return PageRequest.of(safePage, safeSize, Sort.by(direction, "createdAt"));
    }
}
