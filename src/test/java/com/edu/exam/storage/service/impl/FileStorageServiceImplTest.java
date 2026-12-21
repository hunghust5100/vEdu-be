package com.edu.exam.storage.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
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
import com.edu.exam.storage.service.FileValidationService;
import com.edu.exam.storage.service.ObjectKeyGenerator;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class FileStorageServiceImplTest {

    @Mock
    private ObjectStorageClient objectStorageClient;

    @Mock
    private StoredFileRepository storedFileRepository;

    @Mock
    private OutboxService outboxService;

    private FileStorageServiceImpl fileStorageService;

    private UserPrincipal teacher;
    private UserPrincipal student;
    private UserPrincipal admin;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties();
        properties.setDefaultBucket("exam-files");
        properties.setMaxFileSizeBytes(100L * 1024 * 1024);

        TransactionTemplate immediateTx = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };

        fileStorageService = new FileStorageServiceImpl(
                objectStorageClient,
                storedFileRepository,
                new StoredFileMapper(),
                new FileValidationService(properties),
                new ObjectKeyGenerator(),
                properties,
                outboxService,
                immediateTx
        );

        teacher = createPrincipal(UserRole.TEACHER);
        student = createPrincipal(UserRole.STUDENT);
        admin = createPrincipal(UserRole.ADMIN);
    }

    @Test
    void uploadFile_uploadsToS3AndPersistsActiveMetadata() {
        byte[] pdfBytes = "%PDF-1.7\nexam content".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile multipartFile = new MockMultipartFile(
                "file", "DeThiToan.pdf", "application/pdf", pdfBytes
        );

        when(objectStorageClient.providerName()).thenReturn("S3");
        when(objectStorageClient.putObject(any(PutObjectCommand.class)))
                .thenAnswer(inv -> {
                    PutObjectCommand cmd = inv.getArgument(0);
                    return new StoredObjectMetadata(cmd.bucket(), cmd.objectKey(), "etag-1", cmd.contentLength(), cmd.contentType());
                });
        when(storedFileRepository.saveAndFlush(any(StoredFile.class)))
                .thenAnswer(inv -> {
                    StoredFile entity = inv.getArgument(0);
                    entity.setId(UUID.randomUUID());
                    return entity;
                });

        FileResponse response = fileStorageService.uploadFile(
                multipartFile,
                FileCategory.EXAM_DOCUMENT,
                FileVisibility.PRIVATE,
                teacher
        );

        assertThat(response.id()).isNotNull();
        assertThat(response.originalFilename()).isEqualTo("DeThiToan.pdf");
        assertThat(response.status()).isEqualTo(FileStatus.ACTIVE);
        assertThat(response.checksumSha256()).hasSize(64);
        assertThat(response.etag()).isEqualTo("etag-1");
        assertThat(response.ownerId()).isEqualTo(teacher.getId());
    }

    @Test
    void uploadFile_deletesUploadedS3ObjectWhenDatabaseSaveFails() {
        byte[] pdfBytes = "%PDF-1.7\nexam content".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile multipartFile = new MockMultipartFile(
                "file", "DeThiToan.pdf", "application/pdf", pdfBytes
        );

        when(objectStorageClient.providerName()).thenReturn("S3");
        when(objectStorageClient.putObject(any(PutObjectCommand.class)))
                .thenAnswer(inv -> {
                    PutObjectCommand cmd = inv.getArgument(0);
                    return new StoredObjectMetadata(cmd.bucket(), cmd.objectKey(), "etag-1", cmd.contentLength(), cmd.contentType());
                });
        when(storedFileRepository.saveAndFlush(any(StoredFile.class)))
                .thenThrow(new DataIntegrityViolationException("db error"));

        assertThatThrownBy(() -> fileStorageService.uploadFile(
                multipartFile, FileCategory.EXAM_DOCUMENT, FileVisibility.PRIVATE, teacher
        )).isInstanceOf(DataIntegrityViolationException.class);

        verify(objectStorageClient).deleteObject(eq("exam-files"), any(String.class));
    }

    @Test
    void presignUploadAndConfirm_transitionsPendingToActive() {
        UUID fileId = UUID.randomUUID();
        when(objectStorageClient.providerName()).thenReturn("S3");
        when(storedFileRepository.save(any(StoredFile.class)))
                .thenAnswer(inv -> {
                    StoredFile entity = inv.getArgument(0);
                    if (entity.getId() == null) {
                        entity.setId(fileId);
                    }
                    return entity;
                });
        when(objectStorageClient.generatePresignedPutUrl(eq("exam-files"), any(), eq("application/pdf"), any()))
                .thenReturn(new PresignedUrlResult(
                        "http://localhost:9000/exam-files/test.pdf?sig=abc",
                        Instant.now().plusSeconds(600),
                        Map.of("Content-Type", "application/pdf")
                ));

        PresignUploadResponse presigned = fileStorageService.createPresignedUpload(
                new PresignUploadRequest("exam.pdf", "application/pdf", 2048L, FileCategory.EXAM_DOCUMENT, FileVisibility.PRIVATE),
                teacher
        );
        assertThat(presigned.fileId()).isEqualTo(fileId);
        assertThat(presigned.method()).isEqualTo("PUT");

        StoredFile pending = StoredFile.builder()
                .originalFilename("exam.pdf")
                .storedFilename("u.pdf")
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/u.pdf")
                .storageProvider("S3")
                .contentType("application/pdf")
                .sizeBytes(2048L)
                .category(FileCategory.EXAM_DOCUMENT)
                .visibility(FileVisibility.PRIVATE)
                .status(FileStatus.PENDING_UPLOAD)
                .ownerId(teacher.getId())
                .build();
        pending.setId(fileId);

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(pending));
        when(objectStorageClient.headObject("exam-files", pending.getObjectKey()))
                .thenReturn(Optional.of(new StoredObjectMetadata("exam-files", pending.getObjectKey(), "etag-9", 2048L, "application/pdf")));

        FileResponse confirmed = fileStorageService.confirmPresignedUpload(fileId, teacher);
        assertThat(confirmed.status()).isEqualTo(FileStatus.ACTIVE);
        assertThat(confirmed.etag()).isEqualTo("etag-9");
    }

    @Test
    void confirmPresignedUpload_failsWhenObjectMissingInStorage() {
        UUID fileId = UUID.randomUUID();
        StoredFile pending = StoredFile.builder()
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/missing.pdf")
                .category(FileCategory.EXAM_DOCUMENT)
                .status(FileStatus.PENDING_UPLOAD)
                .ownerId(teacher.getId())
                .build();
        pending.setId(fileId);

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(pending));
        when(objectStorageClient.headObject("exam-files", pending.getObjectKey())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileStorageService.confirmPresignedUpload(fileId, teacher))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_INVALID_STATE);
    }

    @Test
    void getFileMetadata_enforcesPrivateOwnershipAndAllowsPublicAndAdmin() {
        UUID fileId = UUID.randomUUID();
        StoredFile privateFile = StoredFile.builder()
                .originalFilename("secret.pdf")
                .storedFilename("s.pdf")
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/s.pdf")
                .storageProvider("S3")
                .contentType("application/pdf")
                .sizeBytes(100)
                .category(FileCategory.EXAM_DOCUMENT)
                .visibility(FileVisibility.PRIVATE)
                .status(FileStatus.ACTIVE)
                .ownerId(teacher.getId())
                .build();
        privateFile.setId(fileId);

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(privateFile));

        assertThatThrownBy(() -> fileStorageService.getFileMetadata(fileId, student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThat(fileStorageService.getFileMetadata(fileId, admin).id()).isEqualTo(fileId);

        privateFile.setVisibility(FileVisibility.PUBLIC);
        assertThat(fileStorageService.getFileMetadata(fileId, student).id()).isEqualTo(fileId);
    }

    @Test
    void downloadPublicFile_streamsPublicActiveAndHidesPrivateOrPending() {
        UUID fileId = UUID.randomUUID();
        byte[] bytes = new byte[]{1, 2, 3, 4};
        StoredFile file = StoredFile.builder()
                .originalFilename("avatar.png")
                .bucket("exam-files")
                .objectKey("user-avatars/2026/12/a.png")
                .contentType("image/png")
                .sizeBytes(bytes.length)
                .etag("etag-1")
                .category(FileCategory.USER_AVATAR)
                .visibility(FileVisibility.PRIVATE)
                .status(FileStatus.ACTIVE)
                .ownerId(student.getId())
                .build();
        file.setId(fileId);

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(file));

        assertThatThrownBy(() -> fileStorageService.downloadPublicFile(fileId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);

        file.setVisibility(FileVisibility.PUBLIC);
        file.setStatus(FileStatus.PENDING_UPLOAD);
        assertThatThrownBy(() -> fileStorageService.downloadPublicFile(fileId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);

        file.setStatus(FileStatus.ACTIVE);
        when(objectStorageClient.getObject("exam-files", file.getObjectKey()))
                .thenReturn(new DownloadedObject(new ByteArrayInputStream(bytes), "image/png", bytes.length, "etag-1"));

        var payload = fileStorageService.downloadPublicFile(fileId);
        assertThat(payload.fileId()).isEqualTo(fileId);
        assertThat(payload.contentType()).isEqualTo("image/png");
        assertThat(payload.sizeBytes()).isEqualTo(bytes.length);
    }

    @Test
    void deleteFile_blocksNonOwnerStudentAndAllowsOwner() {
        UUID fileId = UUID.randomUUID();
        StoredFile teacherFile = StoredFile.builder()
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/a.pdf")
                .category(FileCategory.EXAM_DOCUMENT)
                .visibility(FileVisibility.PUBLIC)
                .status(FileStatus.ACTIVE)
                .ownerId(teacher.getId())
                .build();
        teacherFile.setId(fileId);

        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(teacherFile));

        assertThatThrownBy(() -> fileStorageService.deleteFile(fileId, student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        fileStorageService.deleteFile(fileId, teacher);
        verify(objectStorageClient, never()).deleteObject(any(), any());
        verify(outboxService).publish(
                eq("STORED_FILE"),
                eq(fileId),
                eq(OutboxEventType.STORAGE_DELETE_OBJECT),
                eq(Map.of(
                        "fileId", fileId.toString(),
                        "bucket", "exam-files",
                        "objectKey", teacherFile.getObjectKey()
                ))
        );
        assertThat(teacherFile.getStatus()).isEqualTo(FileStatus.DELETED);
        assertThat(teacherFile.getDeletedAt()).isNotNull();
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase())
                .email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash")
                .fullName("Test " + role.name())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
