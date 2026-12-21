package com.edu.exam.storage.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.config.StorageProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.dto.PresignDownloadResponse;
import com.edu.exam.storage.dto.PresignUploadRequest;
import com.edu.exam.storage.dto.PresignUploadResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.entity.StoredFile;
import com.edu.exam.storage.mapper.StoredFileMapper;
import com.edu.exam.storage.provider.DownloadedObject;
import com.edu.exam.storage.provider.ObjectStorageClient;
import com.edu.exam.storage.provider.PresignedUrlResult;
import com.edu.exam.storage.provider.PutObjectCommand;
import com.edu.exam.storage.provider.StoredObjectMetadata;
import com.edu.exam.storage.repository.StoredFileRepository;
import com.edu.exam.storage.repository.StoredFileSpecification;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.storage.service.FileValidationService;
import com.edu.exam.storage.service.FileValidationService.ValidatedFileInfo;
import com.edu.exam.storage.service.ObjectKeyGenerator;
import com.edu.exam.storage.service.ObjectKeyGenerator.GeneratedObjectKey;
import com.edu.exam.user.entity.UserRole;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Triển khai nghiệp vụ quản lý tệp tin (Direct Upload, Presigned Upload/Confirm, Presigned/Proxy Download,
 * kiểm soát quyền truy cập RBAC/sở hữu và cơ chế bù trừ tránh file mồ côi trên S3).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FileStorageServiceImpl implements FileStorageService {

    private static final long MIN_PRESIGNED_TTL_SECONDS = 60L;

    private final ObjectStorageClient objectStorageClient;
    private final StoredFileRepository storedFileRepository;
    private final StoredFileMapper storedFileMapper;
    private final FileValidationService fileValidationService;
    private final ObjectKeyGenerator objectKeyGenerator;
    private final StorageProperties storageProperties;
    private final OutboxService outboxService;
    private final TransactionTemplate transactionTemplate;

    private record PendingConfirmSnapshot(String bucket, String objectKey, FileCategory category) {
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileResponse uploadFile(
            MultipartFile file,
            FileCategory category,
            FileVisibility visibility,
            UserPrincipal actor
    ) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }
        fileValidationService.validateRoleCategoryAccess(actor, category);

        ValidatedFileInfo validated = fileValidationService.validateMetadata(
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSize(),
                category
        );

        String sha256;
        try (InputStream inspectionStream = file.getInputStream()) {
            sha256 = fileValidationService.validateMagicBytesAndComputeSha256(
                    inspectionStream,
                    validated.normalizedContentType()
            );
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Failed to read uploaded file", ex);
        }

        String bucket = storageProperties.getDefaultBucket().trim();
        GeneratedObjectKey generatedKey = objectKeyGenerator.generate(category, validated.extension());
        FileVisibility resolvedVisibility = visibility != null ? visibility : FileVisibility.PRIVATE;

        StoredObjectMetadata storedMeta = objectStorageClient.putObject(new PutObjectCommand(
                bucket,
                generatedKey.objectKey(),
                validated.normalizedContentType(),
                file.getSize(),
                () -> openMultipartStream(file),
                Map.of(
                        "owner-id", actor.getId().toString(),
                        "category", category.name()
                )
        ));

        try {
            StoredFile entity = StoredFile.builder()
                    .originalFilename(validated.sanitizedFilename())
                    .storedFilename(generatedKey.storedFilename())
                    .bucket(bucket)
                    .objectKey(generatedKey.objectKey())
                    .storageProvider(objectStorageClient.providerName())
                    .contentType(validated.normalizedContentType())
                    .sizeBytes(file.getSize())
                    .checksumSha256(sha256)
                    .etag(storedMeta.etag())
                    .category(category)
                    .visibility(resolvedVisibility)
                    .status(FileStatus.ACTIVE)
                    .ownerId(actor.getId())
                    .build();

            return transactionTemplate.execute(status ->
                    storedFileMapper.toResponse(storedFileRepository.saveAndFlush(entity))
            );
        } catch (RuntimeException ex) {
            compensateDeleteObject(bucket, generatedKey.objectKey());
            throw ex;
        }
    }

    @Override
    @Transactional
    public PresignUploadResponse createPresignedUpload(PresignUploadRequest request, UserPrincipal actor) {
        fileValidationService.validateRoleCategoryAccess(actor, request.category());

        ValidatedFileInfo validated = fileValidationService.validateMetadata(
                request.filename(),
                request.contentType(),
                request.sizeBytes(),
                request.category()
        );

        String bucket = storageProperties.getDefaultBucket().trim();
        GeneratedObjectKey generatedKey = objectKeyGenerator.generate(request.category(), validated.extension());
        FileVisibility resolvedVisibility = request.visibility() != null
                ? request.visibility()
                : FileVisibility.PRIVATE;

        StoredFile entity = StoredFile.builder()
                .originalFilename(validated.sanitizedFilename())
                .storedFilename(generatedKey.storedFilename())
                .bucket(bucket)
                .objectKey(generatedKey.objectKey())
                .storageProvider(objectStorageClient.providerName())
                .contentType(validated.normalizedContentType())
                .sizeBytes(request.sizeBytes())
                .category(request.category())
                .visibility(resolvedVisibility)
                .status(FileStatus.PENDING_UPLOAD)
                .ownerId(actor.getId())
                .build();

        StoredFile saved = storedFileRepository.save(entity);

        Duration ttl = Duration.ofSeconds(storageProperties.getPresignedUploadTtlSeconds());
        PresignedUrlResult presigned = objectStorageClient.generatePresignedPutUrl(
                bucket,
                generatedKey.objectKey(),
                validated.normalizedContentType(),
                ttl
        );

        return new PresignUploadResponse(
                saved.getId(),
                presigned.url(),
                "PUT",
                presigned.requiredHeaders(),
                presigned.expiresAt()
        );
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileResponse confirmPresignedUpload(UUID fileId, UserPrincipal actor) {
        PendingConfirmSnapshot snapshot = transactionTemplate.execute(status -> {
            StoredFile file = findNonDeletedOrThrow(fileId);
            assertCanModify(file, actor);
            if (file.getStatus() != FileStatus.PENDING_UPLOAD) {
                throw new AppException(
                        ErrorCode.FILE_INVALID_STATE,
                        "File is not in PENDING_UPLOAD state (current state: " + file.getStatus() + ")"
                );
            }
            return new PendingConfirmSnapshot(file.getBucket(), file.getObjectKey(), file.getCategory());
        });

        StoredObjectMetadata objectMeta = objectStorageClient.headObject(snapshot.bucket(), snapshot.objectKey())
                .orElseThrow(() -> new AppException(
                        ErrorCode.FILE_INVALID_STATE,
                        "Uploaded object was not found in storage; please complete the PUT upload before confirming"
                ));

        long actualSize = objectMeta.contentLength();
        long maxAllowed = fileValidationService.resolveEffectiveMaxSizeBytes(snapshot.category());
        if (actualSize <= 0 || actualSize > maxAllowed) {
            compensateDeleteObject(snapshot.bucket(), snapshot.objectKey());
            transactionTemplate.executeWithoutResult(status -> {
                StoredFile file = findNonDeletedOrThrow(fileId);
                file.setStatus(FileStatus.DELETED);
                file.setDeletedAt(Instant.now());
                storedFileRepository.save(file);
            });
            if (actualSize <= 0) {
                throw new AppException(ErrorCode.FILE_EMPTY);
            }
            throw new AppException(
                    ErrorCode.FILE_TOO_LARGE,
                    String.format("Uploaded object size %d bytes exceeds limit %d bytes", actualSize, maxAllowed)
            );
        }

        return transactionTemplate.execute(status -> {
            StoredFile file = findNonDeletedOrThrow(fileId);
            assertCanModify(file, actor);
            if (file.getStatus() != FileStatus.PENDING_UPLOAD) {
                throw new AppException(
                        ErrorCode.FILE_INVALID_STATE,
                        "File is not in PENDING_UPLOAD state (current state: " + file.getStatus() + ")"
                );
            }
            file.setSizeBytes(actualSize);
            file.setEtag(objectMeta.etag());
            file.setStatus(FileStatus.ACTIVE);
            return storedFileMapper.toResponse(storedFileRepository.save(file));
        });
    }

    @Override
    public FileResponse getFileMetadata(UUID fileId, UserPrincipal actor) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        assertCanRead(file, actor);
        return storedFileMapper.toResponse(file);
    }

    @Override
    public PageResponse<FileResponse> searchFiles(
            String keyword,
            FileCategory category,
            FileStatus status,
            FileVisibility visibility,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        UUID effectiveOwnerId = hasManageAll(actor) ? ownerId : actor.getId();
        Page<StoredFile> page = storedFileRepository.findAll(
                StoredFileSpecification.withFilters(keyword, category, status, visibility, effectiveOwnerId),
                pageable
        );
        return PageResponse.from(page, storedFileMapper::toResponse);
    }

    @Override
    public PresignDownloadResponse generatePresignedDownload(
            UUID fileId,
            boolean inline,
            Long ttlSeconds,
            UserPrincipal actor
    ) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        assertCanRead(file, actor);
        assertActive(file);

        long resolvedTtlSeconds = resolveDownloadTtlSeconds(ttlSeconds);
        String disposition = buildContentDisposition(file.getOriginalFilename(), inline);

        PresignedUrlResult presigned = objectStorageClient.generatePresignedGetUrl(
                file.getBucket(),
                file.getObjectKey(),
                Duration.ofSeconds(resolvedTtlSeconds),
                disposition,
                file.getContentType()
        );

        return new PresignDownloadResponse(
                file.getId(),
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSizeBytes(),
                presigned.url(),
                presigned.expiresAt()
        );
    }

    @Override
    public FileDownloadPayload downloadFile(UUID fileId, UserPrincipal actor) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        assertCanRead(file, actor);
        assertActive(file);

        return streamFilePayload(file);
    }

    @Override
    public FileDownloadPayload downloadPublicFile(UUID fileId) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        if (file.getVisibility() != FileVisibility.PUBLIC || file.getStatus() != FileStatus.ACTIVE) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }

        return streamFilePayload(file);
    }

    private FileDownloadPayload streamFilePayload(StoredFile file) {
        DownloadedObject downloaded = objectStorageClient.getObject(file.getBucket(), file.getObjectKey());
        return new FileDownloadPayload(
                file.getId(),
                file.getOriginalFilename(),
                file.getContentType(),
                downloaded.contentLength() >= 0 ? downloaded.contentLength() : file.getSizeBytes(),
                downloaded.etag() != null ? downloaded.etag() : file.getEtag(),
                downloaded
        );
    }

    @Override
    @Transactional
    public void deleteFile(UUID fileId, UserPrincipal actor) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        assertCanModify(file, actor);

        file.setStatus(FileStatus.DELETED);
        file.setDeletedAt(Instant.now());
        storedFileRepository.save(file);

        // Xóa vật lý trên S3/MinIO thông qua Transactional Outbox để đảm bảo atomicity và retry tự động
        outboxService.publish(
                "STORED_FILE",
                file.getId(),
                OutboxEventType.STORAGE_DELETE_OBJECT,
                Map.of(
                        "fileId", file.getId().toString(),
                        "bucket", file.getBucket(),
                        "objectKey", file.getObjectKey()
                )
        );
    }

    @Override
    public String generateInternalDownloadUrl(UUID fileId, Duration ttl) {
        StoredFile file = findNonDeletedOrThrow(fileId);
        assertActive(file);

        Duration effectiveTtl = (ttl != null && !ttl.isNegative() && !ttl.isZero())
                ? ttl
                : Duration.ofSeconds(storageProperties.getPresignedDownloadTtlSeconds());

        String disposition = buildContentDisposition(file.getOriginalFilename(), false);
        return objectStorageClient.generateInternalPresignedGetUrl(
                file.getBucket(),
                file.getObjectKey(),
                effectiveTtl,
                disposition,
                file.getContentType()
        ).url();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileResponse uploadInternalBytes(
            byte[] content,
            String filename,
            String contentType,
            FileCategory category,
            FileVisibility visibility,
            UUID ownerId
    ) {
        if (content == null || content.length == 0) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }
        if (ownerId == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Owner ID is required");
        }

        ValidatedFileInfo validated = fileValidationService.validateMetadata(
                filename,
                contentType,
                content.length,
                category
        );
        String sha256 = fileValidationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(content),
                validated.normalizedContentType()
        );

        String bucket = storageProperties.getDefaultBucket().trim();
        GeneratedObjectKey generatedKey = objectKeyGenerator.generate(category, validated.extension());
        FileVisibility resolvedVisibility = visibility != null ? visibility : FileVisibility.PRIVATE;

        StoredObjectMetadata storedMeta = objectStorageClient.putObject(new PutObjectCommand(
                bucket,
                generatedKey.objectKey(),
                validated.normalizedContentType(),
                content.length,
                () -> new ByteArrayInputStream(content),
                Map.of(
                        "owner-id", ownerId.toString(),
                        "category", category.name()
                )
        ));

        try {
            StoredFile entity = StoredFile.builder()
                    .originalFilename(validated.sanitizedFilename())
                    .storedFilename(generatedKey.storedFilename())
                    .bucket(bucket)
                    .objectKey(generatedKey.objectKey())
                    .storageProvider(objectStorageClient.providerName())
                    .contentType(validated.normalizedContentType())
                    .sizeBytes(content.length)
                    .checksumSha256(sha256)
                    .etag(storedMeta.etag())
                    .category(category)
                    .visibility(resolvedVisibility)
                    .status(FileStatus.ACTIVE)
                    .ownerId(ownerId)
                    .build();

            return transactionTemplate.execute(status ->
                    storedFileMapper.toResponse(storedFileRepository.saveAndFlush(entity))
            );
        } catch (RuntimeException ex) {
            compensateDeleteObject(bucket, generatedKey.objectKey());
            throw ex;
        }
    }

    @Override
    public void validateAccessibleMediaFiles(
            Map<UUID, String> expectedMimePrefixByFileId,
            UserPrincipal actor
    ) {
        if (expectedMimePrefixByFileId == null || expectedMimePrefixByFileId.isEmpty()) {
            return;
        }

        List<StoredFile> foundFiles = storedFileRepository.findAllById(expectedMimePrefixByFileId.keySet());
        Map<UUID, StoredFile> fileById = foundFiles.stream()
                .collect(Collectors.toMap(StoredFile::getId, Function.identity()));

        for (Map.Entry<UUID, String> entry : expectedMimePrefixByFileId.entrySet()) {
            UUID fileId = entry.getKey();
            String expectedPrefix = entry.getValue();

            StoredFile storedFile = fileById.get(fileId);
            if (storedFile == null || storedFile.getStatus() != FileStatus.ACTIVE) {
                throw new AppException(
                        ErrorCode.MEDIA_REFERENCE_INVALID,
                        "Referenced file '" + fileId + "' does not exist or is not active"
                );
            }

            if (actor != null
                    && !hasManageAll(actor)
                    && !storedFile.getOwnerId().equals(actor.getId())
                    && storedFile.getVisibility() != FileVisibility.PUBLIC) {
                throw new AppException(
                        ErrorCode.MEDIA_REFERENCE_INVALID,
                        "You do not have permission to attach file '" + fileId + "'"
                );
            }

            if (expectedPrefix != null
                    && !expectedPrefix.isBlank()
                    && (storedFile.getContentType() == null
                    || !storedFile.getContentType().startsWith(expectedPrefix))) {
                throw new AppException(
                        ErrorCode.MEDIA_REFERENCE_INVALID,
                        String.format(
                                "File '%s' has content type '%s', expected prefix '%s'",
                                fileId,
                                storedFile.getContentType(),
                                expectedPrefix
                        )
                );
            }
        }
    }

    @Override
    public void validateAccessibleFileWithMimeWhitelist(
            UUID fileId,
            java.util.Set<String> allowedExactMimes,
            java.util.Set<String> allowedMimePrefixes,
            UserPrincipal actor
    ) {
        if (fileId == null) {
            return;
        }
        StoredFile storedFile = storedFileRepository.findById(fileId)
                .orElseThrow(() -> new AppException(
                        ErrorCode.MEDIA_REFERENCE_INVALID,
                        "Referenced file '" + fileId + "' does not exist or is not active"
                ));
        if (storedFile.getStatus() != FileStatus.ACTIVE) {
            throw new AppException(
                    ErrorCode.MEDIA_REFERENCE_INVALID,
                    "Referenced file '" + fileId + "' does not exist or is not active"
            );
        }
        if (actor != null
                && !hasManageAll(actor)
                && !storedFile.getOwnerId().equals(actor.getId())
                && storedFile.getVisibility() != FileVisibility.PUBLIC) {
            throw new AppException(
                    ErrorCode.MEDIA_REFERENCE_INVALID,
                    "You do not have permission to attach file '" + fileId + "'"
            );
        }

        String contentType = storedFile.getContentType();
        boolean exactMatch = allowedExactMimes != null && contentType != null && allowedExactMimes.contains(contentType);
        boolean prefixMatch = allowedMimePrefixes != null && contentType != null
                && allowedMimePrefixes.stream().anyMatch(contentType::startsWith);
        if (!exactMatch && !prefixMatch) {
            throw new AppException(
                    ErrorCode.MEDIA_REFERENCE_INVALID,
                    String.format("File '%s' has unsupported content type '%s'", fileId, contentType)
            );
        }
    }

    @Override
    public void assertAllPublicMediaFiles(Collection<UUID> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }
        List<StoredFile> foundFiles = storedFileRepository.findAllById(fileIds);
        Map<UUID, StoredFile> fileById = foundFiles.stream()
                .collect(Collectors.toMap(StoredFile::getId, Function.identity()));
        for (UUID fileId : fileIds) {
            if (fileId == null) {
                continue;
            }
            StoredFile storedFile = fileById.get(fileId);
            if (storedFile == null
                    || storedFile.getStatus() != FileStatus.ACTIVE
                    || storedFile.getVisibility() != FileVisibility.PUBLIC) {
                throw new AppException(
                        ErrorCode.MEDIA_REFERENCE_INVALID,
                        "Public exam matrix can only reference PUBLIC media files (fileId: " + fileId + ")"
                );
            }
        }
    }

    @Override
    public Map<UUID, String> resolvePresignedUrls(Collection<UUID> fileIds, Duration ttl) {
        if (fileIds == null || fileIds.isEmpty()) {
            return Map.of();
        }

        Duration effectiveTtl = (ttl != null && !ttl.isNegative() && !ttl.isZero())
                ? ttl
                : Duration.ofSeconds(storageProperties.getPresignedDownloadTtlSeconds());

        List<StoredFile> files = storedFileRepository.findAllById(fileIds);
        Map<UUID, String> resolved = new LinkedHashMap<>();
        for (StoredFile file : files) {
            if (file.getStatus() != FileStatus.ACTIVE) {
                continue;
            }
            String disposition = buildContentDisposition(file.getOriginalFilename(), true);
            String url = objectStorageClient.generatePresignedGetUrl(
                    file.getBucket(),
                    file.getObjectKey(),
                    effectiveTtl,
                    disposition,
                    file.getContentType()
            ).url();
            resolved.put(file.getId(), url);
        }
        return resolved;
    }

    private StoredFile findNonDeletedOrThrow(UUID fileId) {
        StoredFile file = storedFileRepository.findById(fileId)
                .orElseThrow(() -> new AppException(ErrorCode.FILE_NOT_FOUND));
        if (file.getStatus() == FileStatus.DELETED) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
        return file;
    }

    private void assertCanRead(StoredFile file, UserPrincipal actor) {
        if (hasManageAll(actor) || file.getOwnerId().equals(actor.getId())) {
            return;
        }
        if (file.getVisibility() == FileVisibility.PUBLIC && file.getStatus() == FileStatus.ACTIVE) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to access this file");
    }

    private void assertCanModify(StoredFile file, UserPrincipal actor) {
        if (hasManageAll(actor) || file.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to modify this file");
    }

    private void assertActive(StoredFile file) {
        if (file.getStatus() != FileStatus.ACTIVE) {
            throw new AppException(
                    ErrorCode.FILE_INVALID_STATE,
                    "File is not active (current state: " + file.getStatus() + ")"
            );
        }
    }

    private boolean hasManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.FILE_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private long resolveDownloadTtlSeconds(Long requestedTtlSeconds) {
        if (requestedTtlSeconds == null) {
            return storageProperties.getPresignedDownloadTtlSeconds();
        }
        return Math.clamp(
                requestedTtlSeconds,
                MIN_PRESIGNED_TTL_SECONDS,
                storageProperties.getMaxPresignedDownloadTtlSeconds()
        );
    }

    private String buildContentDisposition(String originalFilename, boolean inline) {
        return ContentDisposition.builder(inline ? "inline" : "attachment")
                .filename(originalFilename, StandardCharsets.UTF_8)
                .build()
                .toString();
    }

    private InputStream openMultipartStream(MultipartFile file) {
        try {
            return file.getInputStream();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to open uploaded file stream", ex);
        }
    }

    private void compensateDeleteObject(String bucket, String objectKey) {
        try {
            objectStorageClient.deleteObject(bucket, objectKey);
        } catch (RuntimeException cleanupEx) {
            log.warn("Failed to clean up orphaned object '{}/{}': {}", bucket, objectKey, cleanupEx.getMessage());
        }
    }
}
