package com.edu.exam.questiongroup.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.questiongroup.dto.AddGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupSummaryResponse;
import com.edu.exam.questiongroup.dto.ReorderGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.UpdateQuestionGroupRequest;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.service.QuestionGroupService;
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
 * REST Controller quản lý Ngân hàng Nhóm câu hỏi dùng chung ngữ liệu (ảnh/video/audio/đọc hiểu)
 * và tìm kiếm nhanh theo ID số tăng dần từ 1.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/question-groups")
@RequiredArgsConstructor
@Tag(name = "Question Groups", description = "Ngân hàng nhóm câu hỏi dùng chung ngữ liệu đa phương tiện")
public class QuestionGroupController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "numericId",
            "createdAt",
            "updatedAt",
            "title",
            "subject",
            "grade",
            "defaultPoints",
            "status"
    );

    private final QuestionGroupService questionGroupService;

    @PostMapping
    @PreAuthorize("hasAuthority('QUESTION_CREATE')")
    @Operation(summary = "Tạo nhóm câu hỏi mới (hỗ trợ gắn câu hỏi từ ngân hàng hoặc tạo mới inline)")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> createQuestionGroup(
            @Valid @RequestBody CreateQuestionGroupRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionGroupResponse response = questionGroupService.createQuestionGroup(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Question group created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Tìm kiếm và phân trang ngân hàng nhóm câu hỏi (hỗ trợ lọc theo topic & cấp học)")
    public ResponseEntity<ApiResponse<PageResponse<QuestionGroupSummaryResponse>>> searchQuestionGroups(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(defaultValue = "true") boolean includeSubTopics,
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) QuestionGroupStatus status,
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
        PageResponse<QuestionGroupSummaryResponse> response = questionGroupService.searchQuestionGroups(
                keyword,
                numericId,
                subject,
                grade,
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
    @Operation(summary = "Tìm kiếm và phân trang ngân hàng nhóm câu hỏi kèm đầy đủ ngữ liệu & câu hỏi con")
    public ResponseEntity<ApiResponse<PageResponse<QuestionGroupResponse>>> searchQuestionGroupsDetailed(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(defaultValue = "true") boolean includeSubTopics,
            @RequestParam(required = false) EducationLevel educationLevel,
            @RequestParam(required = false) QuestionGroupStatus status,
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
        PageResponse<QuestionGroupResponse> response = questionGroupService.searchQuestionGroupsDetailed(
                keyword,
                numericId,
                subject,
                grade,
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
    @Operation(summary = "Lấy chi tiết nhóm câu hỏi theo UUID kèm danh sách câu hỏi con")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> getQuestionGroupById(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionGroupService.getQuestionGroupById(id, resolveMediaUrls, principal)
        ));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('QUESTION_READ')")
    @Operation(summary = "Tra cứu nhanh nhóm câu hỏi theo ID số tăng dần từ 1")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> getQuestionGroupByNumericId(
            @PathVariable Long numericId,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                questionGroupService.getQuestionGroupByNumericId(numericId, resolveMediaUrls, principal)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('QUESTION_UPDATE')")
    @Operation(summary = "Cập nhật thông tin và ngữ liệu nhóm câu hỏi")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> updateQuestionGroup(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateQuestionGroupRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionGroupResponse response = questionGroupService.updateQuestionGroup(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Question group updated successfully"));
    }

    @PostMapping("/{id}/questions")
    @PreAuthorize("hasAuthority('QUESTION_UPDATE')")
    @Operation(summary = "Gắn thêm câu hỏi con (chọn từ ngân hàng hoặc tạo mới inline) vào nhóm")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> addQuestionsToGroup(
            @PathVariable UUID id,
            @Valid @RequestBody AddGroupQuestionsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionGroupResponse response = questionGroupService.addQuestionsToGroup(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Questions added to group successfully"));
    }

    @PutMapping("/{id}/questions/reorder")
    @PreAuthorize("hasAuthority('QUESTION_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự câu hỏi con và cập nhật điểm ghi đè trong nhóm")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> reorderGroupQuestions(
            @PathVariable UUID id,
            @Valid @RequestBody ReorderGroupQuestionsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionGroupResponse response = questionGroupService.reorderGroupQuestions(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Group questions reordered successfully"));
    }

    @DeleteMapping("/{id}/questions/{questionId}")
    @PreAuthorize("hasAuthority('QUESTION_UPDATE')")
    @Operation(summary = "Gỡ một câu hỏi khỏi nhóm (không xóa câu hỏi gốc trong ngân hàng)")
    public ResponseEntity<ApiResponse<QuestionGroupResponse>> removeQuestionFromGroup(
            @PathVariable UUID id,
            @PathVariable UUID questionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        QuestionGroupResponse response = questionGroupService.removeQuestionFromGroup(id, questionId, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Question removed from group successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('QUESTION_DELETE')")
    @Operation(summary = "Xóa mềm nhóm câu hỏi (chặn nếu đang sử dụng trong đề thi đã xuất bản)")
    public ResponseEntity<ApiResponse<Void>> deleteQuestionGroup(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        questionGroupService.deleteQuestionGroup(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Question group deleted successfully"));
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
