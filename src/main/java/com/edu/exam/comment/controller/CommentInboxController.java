package com.edu.exam.comment.controller;

import com.edu.exam.comment.dto.CommentInboxItemResponse;
import com.edu.exam.comment.service.QuestionCommentService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller cung cấp Hộp thư thắc mắc cho Giáo viên & Admin theo dõi và phản hồi câu hỏi của học sinh.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/comments")
@RequiredArgsConstructor
@Tag(name = "Question Comments", description = "Hỏi đáp và bình luận trên từng câu hỏi (hỗ trợ đính kèm ảnh)")
public class CommentInboxController {

    private final QuestionCommentService questionCommentService;

    @GetMapping("/inbox")
    @PreAuthorize("hasAuthority('QUESTION_COMMENT_MODERATE')")
    @Operation(summary = "Hộp thư thắc mắc dành cho Giáo viên / Admin (mặc định lọc chưa giải đáp)")
    public ResponseEntity<ApiResponse<PageResponse<CommentInboxItemResponse>>> listInbox(
            @RequestParam(required = false, defaultValue = "false") Boolean resolved,
            @RequestParam(required = false) UUID questionId,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);
        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortDir value: '" + sortDir + "'");
        }
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, "createdAt"));

        return ResponseEntity.ok(ApiResponse.ok(
                questionCommentService.listInbox(resolved, questionId, ownerId, pageable, principal)
        ));
    }
}
