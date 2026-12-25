package com.edu.exam.question.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import com.edu.exam.question.dto.UpdateQuestionRequest;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.service.QuestionService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.entity.EducationLevel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý Ngân hàng Câu hỏi (đủ 7 loại câu hỏi, đa phương tiện và tìm nhanh theo ID số tăng dần).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/questions")
@RequiredArgsConstructor
@Tag(name = "Questions", description = "Ngân hàng câu hỏi (7 loại câu hỏi, đa phương tiện ảnh/video/audio)")
public class QuestionController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "numericId",
            "createdAt",
            "updatedAt",
            "type",
            "subject",
            "grade",
            "difficulty",
            "difficultyLevel",
            "defaultPoints",
            "status"
    );

    private final QuestionService questionService;

    @PostMapping
    @PreAuthorize("hasAuthority('QUESTION_CREATE')")
    @Operation(summary = "Tạo câu hỏi mới trong ngân hàng câu hỏi (hỗ trợ đủ 7 loại)")
    public ResponseEntity<ApiResponse<QuestionResponse>> createQuestion(
            @Valid @RequestBody CreateQuestionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionResponse response = questionService.createQuestion(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Question created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Tìm kiếm và phân trang ngân hàng câu hỏi (hỗ trợ lọc theo loại, môn, mức độ 1-4, topic, tag, ID số, excludeIds)")
    public ResponseEntity<ApiResponse<PageResponse<QuestionSummaryResponse>>> searchQuestions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) QuestionType type,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) QuestionDifficulty difficulty,
            @RequestParam(required = false) Integer difficultyLevel,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(defaultValue = "true") boolean includeSubTopics,
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) QuestionStatus status,
            @RequestParam(required = false) ContentVisibility visibility,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(required = false) List<UUID> excludeIds,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "numericId") String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        PageResponse<QuestionSummaryResponse> response = questionService.searchQuestions(
                keyword,
                numericId,
                type,
                subject,
                grade,
                difficulty,
                difficultyLevel,
                topicId,
                includeSubTopics,
                educationLevel,
                status,
                visibility,
                tag,
                ownerId,
                excludeIds,
                pageable,
                principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/detailed")
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Tìm kiếm và phân trang ngân hàng câu hỏi kèm đầy đủ nội dung (phục vụ hiển thị card)")
    public ResponseEntity<ApiResponse<PageResponse<QuestionResponse>>> searchQuestionsDetailed(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) QuestionType type,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) QuestionDifficulty difficulty,
            @RequestParam(required = false) Integer difficultyLevel,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(defaultValue = "true") boolean includeSubTopics,
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) QuestionStatus status,
            @RequestParam(required = false) ContentVisibility visibility,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(required = false) List<UUID> excludeIds,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "numericId") String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        PageResponse<QuestionResponse> response = questionService.searchQuestionsDetailed(
                keyword,
                numericId,
                type,
                subject,
                grade,
                difficulty,
                difficultyLevel,
                topicId,
                includeSubTopics,
                educationLevel,
                status,
                visibility,
                tag,
                ownerId,
                excludeIds,
                resolveMediaUrls,
                pageable,
                principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Lấy chi tiết câu hỏi theo UUID")
    public ResponseEntity<ApiResponse<QuestionResponse>> getQuestionById(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionService.getQuestionById(id, resolveMediaUrls, principal)
        ));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Tra cứu nhanh câu hỏi theo ID số tăng dần từ 1")
    public ResponseEntity<ApiResponse<QuestionResponse>> getQuestionByNumericId(
            @PathVariable Long numericId,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionService.getQuestionByNumericId(numericId, resolveMediaUrls, principal)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('QUESTION_UPDATE')")
    @Operation(summary = "Cập nhật câu hỏi theo UUID")
    public ResponseEntity<ApiResponse<QuestionResponse>> updateQuestion(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateQuestionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionResponse response = questionService.updateQuestion(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Question updated successfully"));
    }

    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('QUESTION_CREATE')")
    @Operation(summary = "Nhân bản câu hỏi sang bản mới với ID số mới")
    public ResponseEntity<ApiResponse<QuestionResponse>> cloneQuestion(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionResponse response = questionService.cloneQuestion(id, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Question cloned successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('QUESTION_DELETE')")
    @Operation(summary = "Xóa mềm câu hỏi (chặn nếu đang sử dụng trong đề thi đã xuất bản)")
    public ResponseEntity<ApiResponse<Void>> deleteQuestion(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        questionService.deleteQuestion(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Question deleted successfully"));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Unsupported sortBy field: '" + sortBy + "'"
            );
        }

        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Unsupported sortDir value: '" + sortDir + "'"
            );
        }

        return PageRequest.of(safePage, safeSize, Sort.by(direction, sortBy));
    }
}
