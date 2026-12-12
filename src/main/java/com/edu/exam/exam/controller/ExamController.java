package com.edu.exam.exam.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.dto.AddExamSectionItemsBatchRequest;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.CreateExamSectionRequest;
import com.edu.exam.exam.dto.ExamDetailResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamSectionDetailResponse;
import com.edu.exam.exam.dto.ExamSectionItemInput;
import com.edu.exam.exam.dto.ExamSummaryResponse;
import com.edu.exam.exam.dto.ReorderExamSectionItemsRequest;
import com.edu.exam.exam.dto.ReorderExamSectionsRequest;
import com.edu.exam.exam.dto.UpdateExamRequest;
import com.edu.exam.exam.dto.UpdateExamSectionRequest;
import com.edu.exam.exam.dto.UpdateExamStatusRequest;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý Đề thi, các thành phần (sections) và sắp xếp câu hỏi lẻ / nhóm câu hỏi
 * (hỗ trợ Dual-Mode chọn từ ngân hàng hoặc tạo mới inline, tra cứu nhanh theo ID số tăng dần).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/exams")
@RequiredArgsConstructor
@Tag(name = "Exams", description = "Quản lý đề thi nhiều thành phần (tách biệt với tổ chức thi)")
public class ExamController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "numericId",
            "createdAt",
            "updatedAt",
            "title",
            "subject",
            "grade",
            "examType",
            "examCode",
            "schoolYear",
            "durationMinutes",
            "totalPoints",
            "totalQuestions",
            "status"
    );

    private final ExamService examService;

    @PostMapping
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Tạo đề thi mới (chỉ metadata hoặc kèm đầy đủ các phần, hỗ trợ chọn câu từ ngân hàng và nhập mới inline)")
    public ResponseEntity<ApiResponse<ExamFullResponse>> createExam(
            @Valid @RequestBody CreateExamRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamFullResponse response = examService.createExam(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('EXAM_READ')")
    @Operation(summary = "Tìm kiếm và phân trang danh sách đề thi")
    public ResponseEntity<ApiResponse<PageResponse<ExamSummaryResponse>>> searchExams(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long numericId,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) String examType,
            @RequestParam(required = false) String examCode,
            @RequestParam(required = false) String schoolYear,
            @RequestParam(required = false) ExamStatus status,
            @RequestParam(required = false) ContentVisibility visibility,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "numericId") String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        PageResponse<ExamSummaryResponse> response = examService.searchExams(
                keyword,
                numericId,
                subject,
                grade,
                examType,
                examCode,
                schoolYear,
                status,
                visibility,
                ownerId,
                pageable,
                principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_READ')")
    @Operation(summary = "Lấy thông tin tổng quan đề thi theo UUID (kèm danh sách phần tóm tắt)")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> getExamById(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examService.getExamById(id, resolveMediaUrls, principal)
        ));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('EXAM_READ')")
    @Operation(summary = "Tra cứu nhanh đề thi theo ID số tăng dần từ 1")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> getExamByNumericId(
            @PathVariable Long numericId,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examService.getExamByNumericId(numericId, resolveMediaUrls, principal)
        ));
    }

    @GetMapping("/{id}/full")
    @PreAuthorize("hasAuthority('EXAM_READ')")
    @Operation(summary = "Lấy toàn bộ cây đề thi đầy đủ (các phần, câu hỏi lẻ, nhóm câu hỏi và media URLs)")
    public ResponseEntity<ApiResponse<ExamFullResponse>> getExamFull(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resolveMediaUrls,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                examService.getExamFull(id, resolveMediaUrls, principal)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Cập nhật thông tin metadata và hướng dẫn đầu/cuối đề thi")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> updateExam(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExamRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamDetailResponse response = examService.updateExam(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Exam updated successfully"));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('EXAM_PUBLISH')")
    @Operation(summary = "Chuyển trạng thái đề thi (DRAFT / PUBLISHED / ARCHIVED)")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> updateExamStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExamStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamDetailResponse response = examService.updateExamStatus(id, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Exam status updated successfully"));
    }

    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Nhân bản đề thi sang bản nháp mới với ID số mới")
    public ResponseEntity<ApiResponse<ExamFullResponse>> cloneExam(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamFullResponse response = examService.cloneExam(id, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam cloned successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('EXAM_DELETE')")
    @Operation(summary = "Xóa mềm đề thi")
    public ResponseEntity<ApiResponse<Void>> deleteExam(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examService.deleteExam(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Exam deleted successfully"));
    }

    @PostMapping("/{examId}/sections")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Thêm thành phần (section mới) vào đề thi")
    public ResponseEntity<ApiResponse<ExamSectionDetailResponse>> addSection(
            @PathVariable UUID examId,
            @Valid @RequestBody CreateExamSectionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamSectionDetailResponse response = examService.addSection(examId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam section created successfully"));
    }

    @PutMapping("/{examId}/sections/{sectionId}")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Cập nhật tiêu đề, nhãn, giới thiệu phần (có ảnh/video/audio) và điểm phần")
    public ResponseEntity<ApiResponse<ExamSectionDetailResponse>> updateSection(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @Valid @RequestBody UpdateExamSectionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamSectionDetailResponse response = examService.updateSection(examId, sectionId, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Exam section updated successfully"));
    }

    @PutMapping("/{examId}/sections/reorder")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự các thành phần trong đề thi")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> reorderSections(
            @PathVariable UUID examId,
            @Valid @RequestBody ReorderExamSectionsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamDetailResponse response = examService.reorderSections(examId, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Exam sections reordered successfully"));
    }

    @DeleteMapping("/{examId}/sections/{sectionId}")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Xóa một thành phần khỏi đề thi (không xóa câu hỏi gốc trong ngân hàng)")
    public ResponseEntity<ApiResponse<Void>> deleteSection(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examService.deleteSection(examId, sectionId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Exam section deleted successfully"));
    }

    @PostMapping("/{examId}/sections/{sectionId}/items")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Thêm 1 mục (chọn từ ngân hàng câu hỏi/nhóm HOẶC nhập thủ công mới inline) vào thành phần đề thi")
    public ResponseEntity<ApiResponse<ExamSectionDetailResponse>> addItemToSection(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @Valid @RequestBody ExamSectionItemInput input,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamSectionDetailResponse response = examService.addItemToSection(examId, sectionId, input, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Item added to exam section successfully"));
    }

    @PostMapping("/{examId}/sections/{sectionId}/items/batch")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Thêm hàng loạt mục (nhiều câu hỏi/nhóm từ ngân hàng hoặc nhập mới inline) vào thành phần đề thi")
    public ResponseEntity<ApiResponse<ExamSectionDetailResponse>> addItemsBatchToSection(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @Valid @RequestBody AddExamSectionItemsBatchRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamSectionDetailResponse response = examService.addItemsBatchToSection(examId, sectionId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Items added to exam section successfully"));
    }

    @PutMapping("/{examId}/sections/{sectionId}/items/reorder")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự câu hỏi/nhóm và cập nhật số hiệu/điểm ghi đè trong thành phần đề thi")
    public ResponseEntity<ApiResponse<ExamSectionDetailResponse>> reorderSectionItems(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @Valid @RequestBody ReorderExamSectionItemsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamSectionDetailResponse response = examService.reorderSectionItems(examId, sectionId, request, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "Section items reordered successfully"));
    }

    @DeleteMapping("/{examId}/sections/{sectionId}/items/{itemId}")
    @PreAuthorize("hasAuthority('EXAM_UPDATE')")
    @Operation(summary = "Gỡ 1 mục khỏi thành phần đề thi (không xóa câu hỏi/nhóm gốc trong ngân hàng)")
    public ResponseEntity<ApiResponse<Void>> removeItemFromSection(
            @PathVariable UUID examId,
            @PathVariable UUID sectionId,
            @PathVariable UUID itemId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        examService.removeItemFromSection(examId, sectionId, itemId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Item removed from exam section successfully"));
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
