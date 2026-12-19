package com.edu.exam.ocr.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.dto.AiCatalogOptionResponse;
import com.edu.exam.ocr.client.dto.AiCatalogServiceResponse;
import com.edu.exam.ocr.client.dto.AiServiceJobLogResponse;
import com.edu.exam.ocr.dto.CreateOcrJobRequest;
import com.edu.exam.ocr.dto.ImportOcrExamRequest;
import com.edu.exam.ocr.dto.OcrJobResponse;
import com.edu.exam.ocr.dto.OcrJobSummaryResponse;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.service.OcrJobService;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST Controller quản lý tác vụ OCR gọi sang {@code ai-service}, đồng bộ trạng thái và import kết quả thành Đề thi nháp.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/ocr")
@RequiredArgsConstructor
@Tag(name = "OCR", description = "Gửi đề thi PDF sang AI Service để OCR và chuyển đổi thành Đề thi nháp")
public class OcrController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "completedAt",
            "status",
            "sourceFilename",
            "costUsd",
            "durationMs"
    );

    private final OcrJobService ocrJobService;

    @GetMapping("/catalog")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Lấy thông tin dịch vụ OCR và danh sách tùy chọn công khai từ Client Service Catalog của AI Service")
    public ResponseEntity<ApiResponse<AiCatalogServiceResponse>> getOcrCatalog() {
        return ResponseEntity.ok(ApiResponse.ok(ocrJobService.getOcrCatalog()));
    }

    @GetMapping("/configs")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Lấy danh sách tùy chọn OCR công khai (fast, standard, high_accuracy...) từ AI Service Catalog")
    public ResponseEntity<ApiResponse<List<AiCatalogOptionResponse>>> listConfigs() {
        return ResponseEntity.ok(ApiResponse.ok(ocrJobService.listAvailableConfigs()));
    }

    @PostMapping("/jobs")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Tạo tác vụ OCR từ tệp PDF đã tải lên Object Storage (mặc định chạy bất đồng bộ qua Redis Queue)")
    public ResponseEntity<ApiResponse<OcrJobResponse>> submitOcrJob(
            @Valid @RequestBody CreateOcrJobRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        OcrJobResponse response = ocrJobService.submitOcrJob(request, principal);
        HttpStatus status = request.isSync() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        String message = request.isSync() ? "OCR job completed" : "OCR job queued successfully";
        return ResponseEntity.status(status).body(ApiResponse.ok(response, message));
    }

    @PostMapping(value = "/jobs/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('OCR_RUN') and hasAuthority('FILE_UPLOAD')")
    @Operation(summary = "Tải tệp PDF lên Object Storage và gửi chạy OCR ngay trong 1 bước")
    public ResponseEntity<ApiResponse<OcrJobResponse>> uploadAndSubmitOcrJob(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String configCode,
            @RequestParam(defaultValue = "false") boolean sync,
            @RequestParam(defaultValue = "false") boolean autoImport,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        OcrJobResponse response = ocrJobService.uploadAndSubmitOcrJob(
                file, configCode, sync, autoImport, principal
        );
        HttpStatus status = sync ? HttpStatus.OK : HttpStatus.ACCEPTED;
        String message = sync ? "PDF uploaded and OCR completed" : "PDF uploaded and OCR job queued";
        return ResponseEntity.status(status).body(ApiResponse.ok(response, message));
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Tra cứu danh sách lịch sử tác vụ OCR có phân trang và bộ lọc")
    public ResponseEntity<ApiResponse<PageResponse<OcrJobSummaryResponse>>> searchOcrJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) OcrJobStatus status,
            @RequestParam(required = false) UUID sourceFileId,
            @RequestParam(required = false) Boolean imported,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(ApiResponse.ok(ocrJobService.searchOcrJobs(
                keyword, status, sourceFileId, imported, ownerId, pageable, principal
        )));
    }

    @GetMapping("/jobs/{id}")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Xem chi tiết tác vụ OCR kèm kết quả JSON thô và thống kê chi phí")
    public ResponseEntity<ApiResponse<OcrJobResponse>> getOcrJob(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(ocrJobService.getOcrJob(id, principal)));
    }

    @GetMapping("/jobs/{id}/logs")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Xem nhật ký bước xử lý chi tiết từ AI Service (chỉ dành cho ADMIN)")
    public ResponseEntity<ApiResponse<List<AiServiceJobLogResponse>>> getOcrJobLogs(
            @PathVariable UUID id,
            @RequestParam(required = false) Integer limit,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(ocrJobService.getOcrJobLogs(id, limit, principal)));
    }

    @PostMapping("/jobs/{id}/sync")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Chủ động đồng bộ trạng thái và kết quả mới nhất từ AI Service")
    public ResponseEntity<ApiResponse<OcrJobResponse>> syncOcrJob(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                ocrJobService.syncOcrJob(id, principal),
                "OCR job synced successfully"
        ));
    }

    @PostMapping("/jobs/{id}/import-exam")
    @PreAuthorize("hasAuthority('OCR_RUN') and hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Chuyển đổi kết quả OCR thành Đề thi nháp, Nhóm câu hỏi và Ngân hàng Câu hỏi (tự lưu ảnh cắt sang MinIO)")
    public ResponseEntity<ApiResponse<ExamFullResponse>> importExamFromOcrJob(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ImportOcrExamRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ExamFullResponse response = ocrJobService.importExamFromOcrJob(id, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Exam imported from OCR job successfully"));
    }

    @DeleteMapping("/jobs/{id}")
    @PreAuthorize("hasAuthority('OCR_RUN')")
    @Operation(summary = "Xóa mềm bản ghi lịch sử tác vụ OCR (không xóa đề thi đã import hoặc PDF gốc)")
    public ResponseEntity<ApiResponse<Void>> deleteOcrJob(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ocrJobService.deleteOcrJob(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("OCR job deleted successfully"));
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
