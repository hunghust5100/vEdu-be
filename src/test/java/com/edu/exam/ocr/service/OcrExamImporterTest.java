package com.edu.exam.ocr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamItemSourceMode;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class OcrExamImporterTest {

    @Mock
    private AiServiceClient aiServiceClient;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private ExamService examService;

    private OcrExamImporter importer;
    private UserPrincipal teacher;

    @BeforeEach
    void setUp() {
        importer = new OcrExamImporter(aiServiceClient, fileStorageService, examService);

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
    @SuppressWarnings("unchecked")
    void importExam_parsesRealExamExampleJsonAndPersistsCroppedImagesToMinio() throws Exception {
        Map<String, Object> examJson;
        try (InputStream is = getClass().getResourceAsStream("/fixtures/exam.example.json")) {
            assertThat(is).as("Classpath fixture /fixtures/exam.example.json").isNotNull();
            JsonMapper mapper = JsonMapper.builder().build();
            examJson = mapper.readValue(new String(is.readAllBytes(), StandardCharsets.UTF_8), Map.class);
        }

        UUID aiJobId = UUID.randomUUID();
        UUID sourceFileId = UUID.randomUUID();
        UUID uploadedImgId = UUID.randomUUID();
        byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        when(aiServiceClient.downloadJobImage(aiJobId, "p1_fig1.png")).thenReturn(Optional.of(fakePng));
        when(fileStorageService.uploadInternalBytes(
                eq(fakePng),
                eq("p1_fig1.png"),
                eq("image/png"),
                eq(FileCategory.OCR_IMAGE),
                eq(FileVisibility.PRIVATE),
                eq(teacher.getId())
        )).thenReturn(new FileResponse(
                uploadedImgId, "p1_fig1.png", "image/png", fakePng.length,
                "sha", "etag", FileCategory.OCR_IMAGE, FileVisibility.PRIVATE, FileStatus.ACTIVE,
                teacher.getId(), Instant.now(), Instant.now()
        ));

        when(examService.createExam(any(CreateExamRequest.class), eq(teacher)))
                .thenReturn(new ExamFullResponse(
                        UUID.randomUUID(), 1L, "ĐỀ THI THỬ TỐT NGHIỆP THPT 2025", "Toán", "12",
                        null, "101", "2024-2025", null, "vi", 90, null, 7,
                        null, null, sourceFileId, 4, null, true, true, null, null, teacher.getId(), 0L,
                        null, Instant.now(), Instant.now()
                ));

        importer.importExam(examJson, aiJobId, sourceFileId, "fallback", null, teacher);

        ArgumentCaptor<CreateExamRequest> captor = ArgumentCaptor.forClass(CreateExamRequest.class);
        verify(examService).createExam(captor.capture(), eq(teacher));

        CreateExamRequest req = captor.getValue();
        assertThat(req.title()).isEqualTo("ĐỀ THI THỬ TỐT NGHIỆP THPT 2025");
        assertThat(req.subject()).isEqualTo("Toán");
        assertThat(req.grade()).isEqualTo("12");
        assertThat(req.sourceFileId()).isEqualTo(sourceFileId);
        assertThat(req.sections()).hasSize(4);

        // Section 1: 1 single_choice + 1 group (with cropped image uploaded to MinIO)
        var s1 = req.sections().get(0);
        assertThat(s1.items()).hasSize(2);
        assertThat(s1.items().get(0).mode()).isEqualTo(ExamItemSourceMode.NEW_QUESTION);
        assertThat(s1.items().get(0).newQuestion().type()).isEqualTo(QuestionType.SINGLE_CHOICE);
        assertThat(s1.items().get(1).mode()).isEqualTo(ExamItemSourceMode.NEW_QUESTION_GROUP);

        var groupIntroImg = (ImageBlock) s1.items().get(1).newQuestionGroup().introduction().get(1);
        assertThat(groupIntroImg.fileId()).isEqualTo(uploadedImgId);
        assertThat(s1.items().get(1).newQuestionGroup().questions()).hasSize(2);

        // Section 2: true_false -> TRUE_FALSE_MULTI
        var s2 = req.sections().get(1);
        assertThat(s2.items().get(0).newQuestion().type()).isEqualTo(QuestionType.TRUE_FALSE_MULTI);

        // Section 3: short_answer
        var s3 = req.sections().get(2);
        assertThat(s3.items().get(0).newQuestion().type()).isEqualTo(QuestionType.SHORT_ANSWER);

        // Section 4: essay (with parts + rubric + audio)
        var s4 = req.sections().get(3);
        assertThat(s4.items()).hasSize(2);
        assertThat(s4.items().get(0).newQuestion().type()).isEqualTo(QuestionType.ESSAY);
        assertThat(s4.items().get(1).newQuestion().type()).isEqualTo(QuestionType.ESSAY);
    }
}
