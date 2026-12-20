package com.edu.exam.storage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.service.FileValidationService.ValidatedFileInfo;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FileValidationServiceTest {

    private FileValidationService validationService;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties();
        properties.setMaxFileSizeBytes(100L * 1024 * 1024);
        validationService = new FileValidationService(properties);
    }

    @Test
    void validateMetadata_acceptsValidVietnamesePdfForExamDocument() {
        ValidatedFileInfo info = validationService.validateMetadata(
                "../../Đề thi Toán 2026.PDF",
                "application/pdf",
                1024,
                FileCategory.EXAM_DOCUMENT
        );

        assertThat(info.sanitizedFilename()).isEqualTo("Đề thi Toán 2026.PDF");
        assertThat(info.extension()).isEqualTo("pdf");
        assertThat(info.normalizedContentType()).isEqualTo("application/pdf");
    }

    @Test
    void validateMetadata_rejectsOversizedAvatar() {
        long sixMb = 6L * 1024 * 1024;
        assertThatThrownBy(() -> validationService.validateMetadata(
                "avatar.png",
                "image/png",
                sixMb,
                FileCategory.USER_AVATAR
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_TOO_LARGE);
    }

    @Test
    void validateMetadata_rejectsMimeMismatch() {
        assertThatThrownBy(() -> validationService.validateMetadata(
                "exam.pdf",
                "image/png",
                1024,
                FileCategory.EXAM_DOCUMENT
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_UNSUPPORTED_TYPE);
    }

    @Test
    void validateMetadata_rejectsUnsupportedExtension() {
        assertThatThrownBy(() -> validationService.validateMetadata(
                "script.exe",
                "application/octet-stream",
                512,
                FileCategory.EXAM_DOCUMENT
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_UNSUPPORTED_TYPE);
    }

    @Test
    void validateMagicBytesAndComputeSha256_acceptsValidPdfAndPngAndJpegAndWebp() {
        byte[] pdfBytes = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);
        String pdfSha = validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(pdfBytes), "application/pdf"
        );
        assertThat(pdfSha).hasSize(64);

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};
        String pngSha = validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(pngBytes), "image/png"
        );
        assertThat(pngSha).hasSize(64);

        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        String jpegSha = validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(jpegBytes), "image/jpeg"
        );
        assertThat(jpegSha).hasSize(64);

        byte[] webpBytes = "RIFF1234WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);
        String webpSha = validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(webpBytes), "image/webp"
        );
        assertThat(webpSha).hasSize(64);
    }

    @Test
    void validateMagicBytesAndComputeSha256_acceptsGifAudioAndVideoMedia() {
        byte[] gifBytes = "GIF89a\u0001\u0000\u0001\u0000".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(gifBytes), "image/gif"
        )).hasSize(64);

        byte[] mp3Bytes = new byte[]{0x49, 0x44, 0x33, 0x03, 0x00, 0x00};
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(mp3Bytes), "audio/mpeg"
        )).hasSize(64);

        byte[] wavBytes = "RIFF\u0024\u0000\u0000\u0000WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(wavBytes), "audio/wav"
        )).hasSize(64);

        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x6D};
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(mp4Bytes), "video/mp4"
        )).hasSize(64);

        byte[] webmBytes = new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0x00};
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(webmBytes), "video/webm"
        )).hasSize(64);
    }

    @Test
    void validateMagicBytesAndComputeSha256_rejectsSpoofedPdfContent() {
        byte[] fakePdf = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(fakePdf),
                "application/pdf"
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_UNSUPPORTED_TYPE);
    }

    @Test
    void validateRoleCategoryAccess_restrictsStudentToAvatarAndCommentAttachment() {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);

        validationService.validateRoleCategoryAccess(student, FileCategory.USER_AVATAR);
        validationService.validateRoleCategoryAccess(student, FileCategory.COMMENT_ATTACHMENT);
        validationService.validateRoleCategoryAccess(teacher, FileCategory.EXAM_DOCUMENT);

        assertThatThrownBy(() -> validationService.validateRoleCategoryAccess(student, FileCategory.EXAM_DOCUMENT))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_CATEGORY_NOT_ALLOWED);

        validationService.validateRoleCategoryAccess(teacher, FileCategory.LESSON_MATERIAL);
        validationService.validateRoleCategoryAccess(student, FileCategory.SUBMISSION_ATTACHMENT);
        assertThatThrownBy(() -> validationService.validateRoleCategoryAccess(student, FileCategory.LESSON_MATERIAL))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FILE_CATEGORY_NOT_ALLOWED);
    }

    @Test
    void validateMetadataAndMagicBytes_acceptsPptxAndXlsxForLessonMaterial() {
        String pptxMime = "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        String xlsxMime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

        var pptxInfo = validationService.validateMetadata("slides.pptx", pptxMime, 1024, FileCategory.LESSON_MATERIAL);
        assertThat(pptxInfo.normalizedContentType()).isEqualTo(pptxMime);
        var xlsxInfo = validationService.validateMetadata("grades.xlsx", xlsxMime, 1024, FileCategory.LESSON_MATERIAL);
        assertThat(xlsxInfo.normalizedContentType()).isEqualTo(xlsxMime);

        byte[] zipBytes = new byte[]{0x50, 0x4B, 0x03, 0x04, 0x14, 0x00};
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(zipBytes), pptxMime
        )).hasSize(64);
        assertThat(validationService.validateMagicBytesAndComputeSha256(
                new ByteArrayInputStream(zipBytes), xlsxMime
        )).hasSize(64);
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
