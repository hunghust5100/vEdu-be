package com.edu.exam.matrix.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.matrix.dto.CreateExamMatrixRequest;
import com.edu.exam.matrix.dto.ExamMatrixResponse;
import com.edu.exam.matrix.dto.ExamMatrixSummaryResponse;
import com.edu.exam.matrix.dto.GeneratedExamFromMatrixResponse;
import com.edu.exam.matrix.dto.GenerateFromInlineMatrixRequest;
import com.edu.exam.matrix.dto.GenerateFromSavedMatrixRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityRequest;
import com.edu.exam.matrix.dto.MatrixAvailabilityResponse;
import com.edu.exam.matrix.dto.MatrixBankSummaryResponse;
import com.edu.exam.matrix.dto.MatrixPreviewResponse;
import com.edu.exam.matrix.dto.UpdateExamMatrixRequest;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import com.edu.exam.matrix.service.ExamMatrixService;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
 * REST Controller quản lý Mẫu Ma trận Đề thi và Sinh Đề thi nháp ({@code DRAFT}) từ Ngân hàng Câu hỏi.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/exam-matrices")
@RequiredArgsConstructor
@Tag(name = "Exam Matrices", description = "Quản lý mẫu ma trận đề thi và sinh đề từ ngân hàng câu hỏi")
public class ExamMatrixController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "numericId",
            "createdAt",
            "updatedAt",
            "title",
            "subject",
            "grade",
            "examType",
            "schoolYear",
            "durationMinutes",
            "totalPoints",
            "expectedSingleQuestions",
            "expectedGroupCount",
            "status"
    );

    private final ExamMatrixService examMatrixService;

    @PostMapping
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Tạo mẫu ma trận đề thi mới")
    public ResponseEntity<ApiResponse<ExamMatrixResponse>> createMatrix(
            @Valid @RequestBody CreateExamMatrixRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamMatrixResponse response = examMatrixService.createMatrix(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam matrix created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Tìm kiếm và phân trang mẫu ma trận đề thi")
    public ResponseEntity<ApiResponse<PageResponse<ExamMatrixSummaryResponse>>> searchMatrices(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) String examType,
            @RequestParam(required = false) ExamMatrixStatus status,
            @RequestParam(required = false) ContentVisibility visibility,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "numericId") String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        PageResponse<ExamMatrixSummaryResponse> response = examMatrixService.searchMatrices(
                keyword, numericId, subject, grade, examType, status, visibility, ownerId, pageable, principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/bank-summary")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Thống kê nhanh số câu đơn và nhóm câu hỏi hợp lệ trong ngân hàng")
    public ResponseEntity<ApiResponse<MatrixBankSummaryResponse>> getBankSummary(
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(defaultValue = "true") boolean includeSubTopics,
            @RequestParam(defaultValue = "ALL_ACCESSIBLE") MatrixVisibilityScope visibilityScope,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        MatrixBankSummaryResponse response = examMatrixService.getBankSummary(
                subject, grade, topicId, includeSubTopics, visibilityScope, principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Tra cứu mẫu ma trận đề thi theo numericId")
    public ResponseEntity<ApiResponse<ExamMatrixResponse>> getMatrixByNumericId(
            @PathVariable Long numericId,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.getMatrixByNumericId(numericId, resolveMediaUrls, principal)
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Xem chi tiết mẫu ma trận đề thi")
    public ResponseEntity<ApiResponse<ExamMatrixResponse>> getMatrixById(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.getMatrixById(id, resolveMediaUrls, principal)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Cập nhật mẫu ma trận đề thi (hỗ trợ đổi status ACTIVE/ARCHIVED)")
    public ResponseEntity<ApiResponse<ExamMatrixResponse>> updateMatrix(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExamMatrixRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.updateMatrix(id, request, principal),
                "Exam matrix updated successfully"
        ));
    }

    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Nhân bản mẫu ma trận sang mẫu PRIVATE mới")
    public ResponseEntity<ApiResponse<ExamMatrixResponse>> cloneMatrix(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamMatrixResponse response = examMatrixService.cloneMatrix(id, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam matrix cloned successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_DELETE')")
    @Operation(summary = "Xóa mềm mẫu ma trận đề thi")
    public ResponseEntity<ApiResponse<Void>> deleteMatrix(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examMatrixService.deleteMatrix(id, principal);
        return ResponseEntity.ok(ApiResponse.ok(null, "Exam matrix deleted successfully"));
    }

    @GetMapping("/{id}/availability")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Kiểm tra độ khả dụng cho mẫu ma trận đã lưu (có mô phỏng chống trùng chéo)")
    public ResponseEntity<ApiResponse<MatrixAvailabilityResponse>> checkSavedAvailability(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "ALL_ACCESSIBLE") MatrixVisibilityScope visibilityScope,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.checkSavedMatrixAvailability(id, visibilityScope, principal)
        ));
    }

    @PostMapping("/availability")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Kiểm tra độ khả dụng cho định nghĩa ma trận inline")
    public ResponseEntity<ApiResponse<MatrixAvailabilityResponse>> checkInlineAvailability(
            @Valid @RequestBody MatrixAvailabilityRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.checkInlineMatrixAvailability(request, principal)
        ));
    }

    @PostMapping("/{id}/preview")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Sinh thử đề từ mẫu ma trận đã lưu (trả seed xác định)")
    public ResponseEntity<ApiResponse<MatrixPreviewResponse>> previewSavedMatrix(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) GenerateFromSavedMatrixRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.previewSavedMatrix(id, request, principal)
        ));
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Sinh thử đề từ định nghĩa ma trận inline")
    public ResponseEntity<ApiResponse<MatrixPreviewResponse>> previewInlineMatrix(
            @Valid @RequestBody MatrixAvailabilityRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examMatrixService.previewInlineMatrix(request, principal)
        ));
    }

    @PostMapping("/{id}/generate")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Sinh chính thức 1 đề thi nháp (DRAFT) từ mẫu ma trận đã lưu")
    public ResponseEntity<ApiResponse<GeneratedExamFromMatrixResponse>> generateFromSavedMatrix(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) GenerateFromSavedMatrixRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        GeneratedExamFromMatrixResponse response = examMatrixService.generateFromSavedMatrix(id, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam generated from matrix successfully"));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('EXAM_CREATE') and hasAuthority('QUESTION_READ')")
    @Operation(summary = "Sinh chính thức 1 đề thi nháp (DRAFT) từ định nghĩa ma trận inline")
    public ResponseEntity<ApiResponse<GeneratedExamFromMatrixResponse>> generateFromInlineMatrix(
            @Valid @RequestBody GenerateFromInlineMatrixRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        GeneratedExamFromMatrixResponse response = examMatrixService.generateFromInlineMatrix(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam generated from inline matrix successfully"));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), AppConstants.MAX_SIZE);
        String resolvedSortBy = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : null;
        if (resolvedSortBy == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sort field: " + sortBy);
        }
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir != null ? sortDir.trim().toLowerCase(Locale.ROOT) : "")
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return PageRequest.of(safePage, safeSize, Sort.by(direction, resolvedSortBy));
    }
}
