package com.edu.exam.storage.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.dto.PresignDownloadResponse;
import com.edu.exam.storage.dto.PresignUploadRequest;
import com.edu.exam.storage.dto.PresignUploadResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.provider.DownloadedObject;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

/**
 * Hợp đồng dịch vụ quản lý lưu trữ, tải lên, tải xuống và phân quyền tệp tin trên Object Storage.
 */
public interface FileStorageService {

    record FileDownloadPayload(
            UUID fileId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String etag,
            DownloadedObject downloadedObject
    ) {
    }

    FileResponse uploadFile(
            MultipartFile file,
            FileCategory category,
            FileVisibility visibility,
            UserPrincipal actor
    );

    PresignUploadResponse createPresignedUpload(PresignUploadRequest request, UserPrincipal actor);

    FileResponse confirmPresignedUpload(UUID fileId, UserPrincipal actor);

    FileResponse getFileMetadata(UUID fileId, UserPrincipal actor);

    PageResponse<FileResponse> searchFiles(
            String keyword,
            FileCategory category,
            FileStatus status,
            FileVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    PresignDownloadResponse generatePresignedDownload(
            UUID fileId,
            boolean inline,
            Long ttlSeconds,
            UserPrincipal actor
    );

    FileDownloadPayload downloadFile(UUID fileId, UserPrincipal actor);

    /**
     * Tải tệp tin công khai (chỉ cho phép tệp {@code visibility = PUBLIC} và {@code status = ACTIVE}).
     */
    FileDownloadPayload downloadPublicFile(UUID fileId);

    void deleteFile(UUID fileId, UserPrincipal actor);

    /**
     * Sinh Presigned GET URL nội bộ (phục vụ truyền {@code file_url} sang ai-service khi chạy OCR).
     */
    String generateInternalDownloadUrl(UUID fileId, Duration ttl);

    /**
     * Lưu mảng byte nội bộ lên Object Storage (phục vụ lưu ảnh cắt OCR hoặc tệp xuất đề thi).
     */
    FileResponse uploadInternalBytes(
            byte[] content,
            String filename,
            String contentType,
            FileCategory category,
            FileVisibility visibility,
            UUID ownerId
    );

    /**
     * Xác thực hàng loạt các {@code fileId} media (ảnh/audio/video) được nhúng trong nội dung câu hỏi/đề thi.
     */
    void validateAccessibleMediaFiles(Map<UUID, String> expectedMimePrefixByFileId, UserPrincipal actor);

    /**
     * Xác thực 1 {@code fileId} tồn tại, {@code ACTIVE}, có quyền truy cập và MIME khớp whitelist chính xác hoặc prefix.
     */
    void validateAccessibleFileWithMimeWhitelist(
            UUID fileId,
            Set<String> allowedExactMimes,
            Set<String> allowedMimePrefixes,
            UserPrincipal actor
    );

    /**
     * Xác thực toàn bộ {@code fileId} đều tồn tại, {@code ACTIVE} và có {@code visibility = PUBLIC}
     * (dùng khi lưu mẫu ma trận {@code PUBLIC} để tránh lỗi phân quyền cho giáo viên khác khi generate/clone).
     */
    void assertAllPublicMediaFiles(Collection<UUID> fileIds);

    /**
     * Sinh hàng loạt Presigned GET URL (inline) cho danh sách {@code fileId} chỉ trong 1 câu truy vấn DB.
     */
    Map<UUID, String> resolvePresignedUrls(Collection<UUID> fileIds, Duration ttl);
}
