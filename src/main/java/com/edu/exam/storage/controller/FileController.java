package com.edu.exam.storage.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.dto.PresignDownloadResponse;
import com.edu.exam.storage.dto.PresignUploadRequest;
import com.edu.exam.storage.dto.PresignUploadResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.provider.DownloadedObject;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.storage.service.FileStorageService.FileDownloadPayload;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * REST Controller quản lý tải lên (Direct Multipart & Presigned PUT), tải xuống (Presigned GET & Proxy Stream),
 * tra cứu metadata và xóa tệp tin trên Object Storage chuẩn S3.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/files")
@RequiredArgsConstructor
@Tag(name = "Files", description = "Quản lý lưu trữ và tải tệp tin trên Object Storage (S3)")
public class FileController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "originalFilename",
            "contentType",
            "sizeBytes",
            "category",
            "visibility",
            "status"
    );

    private final FileStorageService fileStorageService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('FILE_UPLOAD')")
    @Operation(summary = "Tải tệp tin trực tiếp lên Object Storage (multipart/form-data)")
    public ResponseEntity<ApiResponse<FileResponse>> uploadFile(
            @RequestPart("file") MultipartFile file,
            @RequestParam FileCategory category,
            @RequestParam(required = false, defaultValue = "PRIVATE") FileVisibility visibility,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        FileResponse response = fileStorageService.uploadFile(file, category, visibility, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "File uploaded successfully"));
    }

    @PostMapping("/presign-upload")
    @PreAuthorize("hasAuthority('FILE_UPLOAD')")
    @Operation(summary = "Tạo Presigned PUT URL để client đẩy tệp trực tiếp lên Object Storage")
    public ResponseEntity<ApiResponse<PresignUploadResponse>> createPresignedUpload(
            @Valid @RequestBody PresignUploadRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        PresignUploadResponse response = fileStorageService.createPresignedUpload(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Presigned upload URL generated successfully"));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('FILE_UPLOAD')")
    @Operation(summary = "Xác nhận tệp đã được tải lên thành công qua Presigned PUT URL")
    public ResponseEntity<ApiResponse<FileResponse>> confirmPresignedUpload(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        FileResponse response = fileStorageService.confirmPresignedUpload(id, principal);
        return ResponseEntity.ok(ApiResponse.ok(response, "File upload confirmed successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('FILE_READ')")
    @Operation(summary = "Tìm kiếm và phân trang danh sách tệp tin")
    public ResponseEntity<ApiResponse<PageResponse<FileResponse>>> searchFiles(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) FileCategory category,
            @RequestParam(required = false) FileStatus status,
            @RequestParam(required = false) FileVisibility visibility,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_BY) String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        PageResponse<FileResponse> response = fileStorageService.searchFiles(
                keyword,
                category,
                status,
                visibility,
                ownerId,
                pageable,
                principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FILE_READ')")
    @Operation(summary = "Lấy thông tin metadata của tệp tin theo ID")
    public ResponseEntity<ApiResponse<FileResponse>> getFileMetadata(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(fileStorageService.getFileMetadata(id, principal)));
    }

    @GetMapping("/{id}/presign-download")
    @PreAuthorize("hasAuthority('FILE_READ')")
    @Operation(summary = "Tạo Presigned GET URL ngắn hạn để tải hoặc xem trước tệp tin")
    public ResponseEntity<ApiResponse<PresignDownloadResponse>> generatePresignedDownload(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean inline,
            @RequestParam(required = false) Long ttlSeconds,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        PresignDownloadResponse response = fileStorageService.generatePresignedDownload(
                id,
                inline,
                ttlSeconds,
                principal
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/public/{id}")
    @Operation(summary = "Xem/tải trực tiếp tệp tin công khai (ảnh đại diện, media công khai) với cache dài hạn")
    public ResponseEntity<StreamingResponseBody> downloadPublicFile(
            @PathVariable UUID id
    ) {
        FileDownloadPayload payload = fileStorageService.downloadPublicFile(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDisposition(
                ContentDisposition.builder("inline")
                        .filename(payload.originalFilename(), StandardCharsets.UTF_8)
                        .build()
        );
        headers.setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        headers.set("X-Content-Type-Options", "nosniff");
        if (payload.sizeBytes() >= 0) {
            headers.setContentLength(payload.sizeBytes());
        }
        if (payload.etag() != null && !payload.etag().isBlank()) {
            headers.setETag("\"" + payload.etag() + "\"");
        }

        StreamingResponseBody body = outputStream -> {
            try (DownloadedObject downloaded = payload.downloadedObject()) {
                downloaded.inputStream().transferTo(outputStream);
            }
        };

        return ResponseEntity.ok()
                .headers(headers)
                .body(body);
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAuthority('FILE_READ')")
    @Operation(summary = "Tải tệp tin trực tiếp (streaming) qua backend")
    public ResponseEntity<StreamingResponseBody> downloadFile(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean inline,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        FileDownloadPayload payload = fileStorageService.downloadFile(id, principal);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDisposition(
                ContentDisposition.builder(inline ? "inline" : "attachment")
                        .filename(payload.originalFilename(), StandardCharsets.UTF_8)
                        .build()
        );
        if (payload.sizeBytes() >= 0) {
            headers.setContentLength(payload.sizeBytes());
        }
        if (payload.etag() != null && !payload.etag().isBlank()) {
            headers.setETag("\"" + payload.etag() + "\"");
        }

        StreamingResponseBody body = outputStream -> {
            try (DownloadedObject downloaded = payload.downloadedObject()) {
                downloaded.inputStream().transferTo(outputStream);
            }
        };

        return ResponseEntity.ok()
                .headers(headers)
                .body(body);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('FILE_DELETE')")
    @Operation(summary = "Xóa tệp tin trên Object Storage và đánh dấu đã xóa trong cơ sở dữ liệu")
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        fileStorageService.deleteFile(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("File deleted successfully"));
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
