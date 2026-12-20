package com.edu.exam.examsession.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.examsession.dto.AssignExamSessionUsersRequest;
import com.edu.exam.examsession.dto.CreateExamSessionRequest;
import com.edu.exam.examsession.dto.ExamSessionAssigneeResponse;
import com.edu.exam.examsession.dto.ExamSessionEligibilityResponse;
import com.edu.exam.examsession.dto.ExamSessionResponse;
import com.edu.exam.examsession.dto.UpdateExamSessionRequest;
import com.edu.exam.examsession.dto.UpdateExamSessionStatusRequest;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.service.ExamSessionService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý tổ chức thi / giao bài kiểm tra ({@code ExamSession}).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/exam-sessions")
@RequiredArgsConstructor
@Tag(name = "Exam Sessions", description = "Tổ chức thi, giao bài, lịch mở/đóng, mật khẩu phòng thi và chốt đề")
public class ExamSessionController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "numericId", "title", "scopeType", "status", "openAt", "closeAt", "durationMinutes", "createdAt", "updatedAt"
    );

    private final ExamSessionService examSessionService;

    @PostMapping
    @PreAuthorize("hasAuthority('EXAM_SESSION_CREATE')")
    @Operation(summary = "Tạo kỳ thi mới (trạng thái DRAFT)")
    public ResponseEntity<ApiResponse<ExamSessionResponse>> createSession(
            @Valid @RequestBody CreateExamSessionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(examSessionService.createSession(request, principal), "Exam session created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXAM_SESSION_READ')")
    @Operation(summary = "Tìm kiếm và phân trang kỳ thi")
    public ResponseEntity<ApiResponse<PageResponse<ExamSessionResponse>>> searchSessions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ExamSessionScopeType scopeType,
            @RequestParam(required = false) UUID classroomId,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) UUID lessonId,
            @RequestParam(required = false) UUID examId,
            @RequestParam(required = false) ExamSessionStatus status,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(ApiResponse.ok(examSessionService.searchSessions(
                keyword, scopeType, classroomId, courseId, lessonId, examId, status, ownerId, pageable, principal
        )));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_SESSION_READ')")
    @Operation(summary = "Chi tiết kỳ thi (không lộ đáp án gốc và mật khẩu)")
    public ResponseEntity<ApiResponse<ExamSessionResponse>> getSessionById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(examSessionService.getSessionById(id, principal)));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('EXAM_SESSION_READ')")
    @Operation(summary = "Tra cứu nhanh kỳ thi theo numericId")
    public ResponseEntity<ApiResponse<ExamSessionResponse>> getSessionByNumericId(
            @PathVariable Long numericId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(examSessionService.getSessionByNumericId(numericId, principal)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_SESSION_UPDATE')")
    @Operation(summary = "Cập nhật lịch và luật thi")
    public ResponseEntity<ApiResponse<ExamSessionResponse>> updateSession(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExamSessionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examSessionService.updateSession(id, request, principal),
                "Exam session updated successfully"
        ));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('EXAM_SESSION_MANAGE')")
    @Operation(summary = "Chuyển trạng thái kỳ thi (PUBLISH tự chốt exam_snapshot)")
    public ResponseEntity<ApiResponse<ExamSessionResponse>> updateSessionStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExamSessionStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examSessionService.updateSessionStatus(id, request, principal),
                "Exam session status updated successfully"
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_SESSION_DELETE')")
    @Operation(summary = "Xóa mềm kỳ thi (chạy ExamSessionDeletionHook)")
    public ResponseEntity<ApiResponse<Void>> deleteSession(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examSessionService.deleteSession(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Exam session deleted successfully"));
    }

    @PostMapping("/{id}/assignees")
    @PreAuthorize("hasAuthority('EXAM_SESSION_MANAGE')")
    @Operation(summary = "Giao đích danh học sinh hoặc cộng thêm thời gian/lượt thi")
    public ResponseEntity<ApiResponse<List<ExamSessionAssigneeResponse>>> assignUsers(
            @PathVariable UUID id,
            @Valid @RequestBody AssignExamSessionUsersRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examSessionService.assignUsers(id, request, principal),
                "Assignees updated successfully"
        ));
    }

    @DeleteMapping("/{id}/assignees/{userId}")
    @PreAuthorize("hasAuthority('EXAM_SESSION_MANAGE')")
    @Operation(summary = "Gỡ học sinh khỏi danh sách giao riêng của kỳ thi")
    public ResponseEntity<ApiResponse<Void>> unassignUser(
            @PathVariable UUID id,
            @PathVariable UUID userId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examSessionService.unassignUser(id, userId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Assignee removed successfully"));
    }

    @GetMapping("/{id}/eligibility")
    @PreAuthorize("hasAuthority('ATTEMPT_TAKE')")
    @Operation(summary = "Kiểm tra điều kiện vào thi của học sinh hiện tại")
    public ResponseEntity<ApiResponse<ExamSessionEligibilityResponse>> checkEligibility(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(examSessionService.checkEligibility(id, principal)));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortBy field: '" + sortBy + "'");
        }
        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortDir value: '" + sortDir + "'");
        }
        return PageRequest.of(safePage, safeSize, Sort.by(direction, sortBy));
    }
}
