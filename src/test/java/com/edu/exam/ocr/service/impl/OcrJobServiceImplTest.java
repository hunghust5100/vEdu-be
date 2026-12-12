package com.edu.exam.ocr.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.ocr.client.dto.AiServiceJobResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import com.edu.exam.ocr.dto.CreateOcrJobRequest;
import com.edu.exam.ocr.dto.OcrJobResponse;
import com.edu.exam.ocr.entity.OcrJob;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.repository.OcrJobRepository;
import com.edu.exam.ocr.service.OcrExamImporter;
import com.edu.exam.ocr.service.OcrWebhookVerifier;
import com.edu.exam.security.CustomUserDetailsService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class OcrJobServiceImplTest {

    @Mock
    private OcrJobRepository ocrJobRepository;

    @Mock
    private AiServiceClient aiServiceClient;

    @Mock
    private OcrExamImporter ocrExamImporter;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private CustomUserDetailsService customUserDetailsService;

    private OcrWebhookVerifier webhookVerifier;
    private OcrJobServiceImpl service;
    private UserPrincipal teacher;

    @BeforeEach
    void setUp() {
        AiServiceProperties props = new AiServiceProperties();
        props.setWebhookSecret("test-webhook-secret");
        props.setPresignedFileTtlSeconds(3600);
        webhookVerifier = new OcrWebhookVerifier(props);

        service = new OcrJobServiceImpl(
                ocrJobRepository,
                aiServiceClient,
                props,
                webhookVerifier,
                ocrExamImporter,
                fileStorageService,
                customUserDetailsService,
                JsonMapper.builder().build()
        );

        User user = User.builder()
                .username("teacher")
                .email("teacher@exam.local")
                .passwordHash("hash")
                .fullName("Teacher")
                .role(UserRole.TEACHER)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        teacher = UserPrincipal.from(user);
    }

    @Test
    void submitOcrJob_validatesPdfAndDispatchesPresignedUrlToAiService() {
        UUID fileId = UUID.randomUUID();
        UUID localJobId = UUID.randomUUID();
        UUID aiJobId = UUID.randomUUID();

        when(fileStorageService.getFileMetadata(fileId, teacher)).thenReturn(new FileResponse(
                fileId, "DeToan.pdf", "application/pdf", 1024L,
                "sha", "etag", FileCategory.EXAM_DOCUMENT, FileVisibility.PRIVATE, FileStatus.ACTIVE,
                teacher.getId(), Instant.now(), Instant.now()
        ));
        when(ocrJobRepository.saveAndFlush(any(OcrJob.class))).thenAnswer(inv -> {
            OcrJob j = inv.getArgument(0);
            j.setId(localJobId);
            return j;
        });
        when(fileStorageService.generateInternalDownloadUrl(eq(fileId), any()))
                .thenReturn("http://localhost:9000/exam-files/DeToan.pdf?sig=xyz");
        when(aiServiceClient.enqueueOcrJob(any(AiServiceRunRequest.class))).thenReturn(new AiServiceJobResponse(
                aiJobId, localJobId.toString(), "ocr", "llm", "gemini-2.5-flash", "queued",
                null, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, Map.of(), null, null, "pending",
                Instant.now(), null
        ));
        when(ocrJobRepository.save(any(OcrJob.class))).thenAnswer(inv -> inv.getArgument(0));

        OcrJobResponse response = service.submitOcrJob(
                new CreateOcrJobRequest(fileId, "default", null, null, null, false, true),
                teacher
        );

        assertThat(response.id()).isEqualTo(localJobId);
        assertThat(response.aiJobId()).isEqualTo(aiJobId);
        assertThat(response.status()).isEqualTo(OcrJobStatus.QUEUED);
        assertThat(response.autoImport()).isTrue();
    }

    @Test
    void submitOcrJob_rejectsNonPdfFile() {
        UUID fileId = UUID.randomUUID();
        when(fileStorageService.getFileMetadata(fileId, teacher)).thenReturn(new FileResponse(
                fileId, "avatar.png", "image/png", 512L,
                "sha", "etag", FileCategory.USER_AVATAR, FileVisibility.PRIVATE, FileStatus.ACTIVE,
                teacher.getId(), Instant.now(), Instant.now()
        ));

        assertThatThrownBy(() -> service.submitOcrJob(
                new CreateOcrJobRequest(fileId, null, null, null, null, false, false),
                teacher
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.OCR_SOURCE_FILE_INVALID);
    }

    @Test
    void handleAiWebhook_verifiesSignatureUpdatesJobAndTriggersAutoImport() {
        UUID localJobId = UUID.randomUUID();
        UUID aiJobId = UUID.randomUUID();
        UUID importedExamId = UUID.randomUUID();

        OcrJob existing = OcrJob.builder()
                .aiJobId(aiJobId)
                .sourceFileId(UUID.randomUUID())
                .sourceFilename("DeToan.pdf")
                .status(OcrJobStatus.QUEUED)
                .autoImport(true)
                .ownerId(teacher.getId())
                .build();
        existing.setId(localJobId);

        String webhookJson = """
                {
                  "event": "job.completed",
                  "job_id": "%s",
                  "external_id": "%s",
                  "service_code": "ocr",
                  "pipeline_type": "llm",
                  "model": "gemini-2.5-flash",
                  "status": "succeeded",
                  "output": {
                    "exam": {"schemaVersion": "1.0", "meta": {"title": "Đề Toán"}, "sections": []},
                    "schema_errors": []
                  },
                  "usage": {
                    "input_tokens": 1200,
                    "output_tokens": 800,
                    "cost_usd": "0.0025",
                    "duration_ms": 4500
                  }
                }
                """.formatted(aiJobId, localJobId);
        byte[] rawBody = webhookJson.getBytes(StandardCharsets.UTF_8);
        String signature = webhookVerifier.sign(rawBody);

        when(ocrJobRepository.findByIdAndDeletedAtIsNull(localJobId)).thenReturn(Optional.of(existing));
        when(ocrJobRepository.save(any(OcrJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customUserDetailsService.loadUserById(teacher.getId())).thenReturn(teacher);
        when(ocrExamImporter.importExam(any(), eq(aiJobId), any(), any(), eq(null), eq(teacher)))
                .thenReturn(new ExamFullResponse(
                        importedExamId, 10L, "Đề Toán", null, null, null, null, null, null, "vi",
                        null, null, 0, null, null, existing.getSourceFileId(), null, false, false,
                        null, null, teacher.getId(), 0L, List.of(), Instant.now(), Instant.now()
                ));

        service.handleAiWebhook(rawBody, signature, "job.completed");

        assertThat(existing.getStatus()).isEqualTo(OcrJobStatus.SUCCEEDED);
        assertThat(existing.getInputTokens()).isEqualTo(1200);
        assertThat(existing.getOutputTokens()).isEqualTo(800);
        assertThat(existing.getImportedExamId()).isEqualTo(importedExamId);
        verify(ocrExamImporter).importExam(any(), eq(aiJobId), eq(existing.getSourceFileId()), eq("DeToan"), eq(null), eq(teacher));
    }
}
