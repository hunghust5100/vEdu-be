package com.edu.exam.matrix.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock.ImageBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exam.dto.CreateExamRequest;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.dto.ExamItemSourceMode;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.service.ExamService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.matrix.dto.CreateExamMatrixRequest;
import com.edu.exam.matrix.dto.ExamMatrixResponse;
import com.edu.exam.matrix.dto.GeneratedExamFromMatrixResponse;
import com.edu.exam.matrix.dto.GenerateFromSavedMatrixRequest;
import com.edu.exam.matrix.dto.MatrixCellDefinition;
import com.edu.exam.matrix.dto.MatrixSectionDefinition;
import com.edu.exam.matrix.dto.UpdateExamMatrixRequest;
import com.edu.exam.matrix.entity.ExamMatrix;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.repository.ExamMatrixRepository;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.GroupCandidate;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.SingleQuestionCandidate;
import com.edu.exam.matrix.service.ExamMatrixSelector;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamMatrixServiceImplTest {

    @Mock private ExamMatrixRepository examMatrixRepository;
    @Mock private MatrixCandidateQueryRepository candidateQueryRepository;
    @Mock private ExamService examService;
    @Mock private QuestionRepository questionRepository;
    @Mock private QuestionGroupRepository questionGroupRepository;
    @Mock private QuestionMapper questionMapper;
    @Mock private TopicService topicService;
    @Mock private ContentBlockService contentBlockService;
    @Mock private FileStorageService fileStorageService;
    @Mock private NumericIdGenerator numericIdGenerator;

    private ExamMatrixServiceImpl service;
    private UserPrincipal teacher;
    private UserPrincipal otherTeacher;

    @BeforeEach
    void setUp() {
        service = new ExamMatrixServiceImpl(
                examMatrixRepository,
                candidateQueryRepository,
                new ExamMatrixSelector(),
                examService,
                questionRepository,
                questionGroupRepository,
                questionMapper,
                topicService,
                contentBlockService,
                fileStorageService,
                numericIdGenerator
        );
        teacher = principal(UserRole.TEACHER);
        otherTeacher = principal(UserRole.TEACHER);
    }

    @Test
    void createMatrix_computesExpectedStatsAndGuardsPublicMedia() {
        UUID fileId = UUID.randomUUID();
        ImageBlock img = new ImageBlock(fileId, "cap", "photo", null, null, null, null);
        MatrixSectionDefinition sec = new MatrixSectionDefinition(
                "Phần I", "Đề", null, BigDecimal.TEN, false, false, false,
                List.of(
                        new MatrixCellDefinition(MatrixItemKind.SINGLE_QUESTION, 4, null, true, true,
                                QuestionDifficulty.RECOGNITION, null, null, false, false,
                                null, null, null, null, BigDecimal.ONE, null),
                        new MatrixCellDefinition(MatrixItemKind.QUESTION_GROUP, 2, null, true, true,
                                null, null, null, false, false,
                                3, 5, null, null, null, null)
                )
        );
        CreateExamMatrixRequest req = new CreateExamMatrixRequest(
                "Ma trận Toán 12", "Mô tả", "Toán", "12", "HK1", "2025-2026", null, "vi",
                90, BigDecimal.TEN, List.of(img), null, List.of(sec), ContentVisibility.PUBLIC
        );

        when(numericIdGenerator.nextId(NumericIdSequence.EXAM_MATRIX)).thenReturn(11L);
        when(contentBlockService.normalizeAndCollectMedia(eq(List.of(img)), eq(false), eq("instructions"), any()))
                .thenAnswer(inv -> {
                    Map<UUID, String> collector = inv.getArgument(3);
                    collector.put(fileId, "image/");
                    return List.of(img);
                });
        when(examMatrixRepository.save(any(ExamMatrix.class))).thenAnswer(inv -> {
            ExamMatrix m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            m.setCreatedAt(Instant.now());
            m.setUpdatedAt(Instant.now());
            m.setVersion(0L);
            return m;
        });

        ExamMatrixResponse resp = service.createMatrix(req, teacher);
        assertThat(resp.numericId()).isEqualTo(11L);
        assertThat(resp.expectedSingleQuestions()).isEqualTo(4);
        assertThat(resp.expectedGroupCount()).isEqualTo(2);
        assertThat(resp.expectedTotalQuestionsMin()).isEqualTo(10);
        assertThat(resp.expectedTotalQuestionsMax()).isEqualTo(14);
        verify(fileStorageService).assertAllPublicMediaFiles(Set.of(fileId));

        doThrow(new AppException(ErrorCode.MEDIA_REFERENCE_INVALID, "not public"))
                .when(fileStorageService).assertAllPublicMediaFiles(Set.of(fileId));
        assertThatThrownBy(() -> service.createMatrix(req, teacher))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.MEDIA_REFERENCE_INVALID);
    }

    @Test
    void updateMatrix_rejectsDeletedStatusAndNonOwner() {
        UUID matrixId = UUID.randomUUID();
        ExamMatrix existing = savedMatrix(matrixId, teacher.getId(), ContentVisibility.PRIVATE);
        when(examMatrixRepository.findByIdAndStatusNot(matrixId, ExamMatrixStatus.DELETED))
                .thenReturn(Optional.of(existing));

        UpdateExamMatrixRequest badStatus = new UpdateExamMatrixRequest(
                "T", null, "Toán", "12", null, null, null, "vi", 60, BigDecimal.TEN,
                null, null, existing.getSections(), ExamMatrixStatus.DELETED, ContentVisibility.PRIVATE
        );
        assertThatThrownBy(() -> service.updateMatrix(matrixId, badStatus, teacher))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_REQUEST);

        UpdateExamMatrixRequest archiveReq = new UpdateExamMatrixRequest(
                "T", null, "Toán", "12", null, null, null, "vi", 60, BigDecimal.TEN,
                null, null, existing.getSections(), ExamMatrixStatus.ARCHIVED, ContentVisibility.PRIVATE
        );
        assertThatThrownBy(() -> service.updateMatrix(matrixId, archiveReq, otherTeacher))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void cloneMatrix_andSoftDelete_workProperly() {
        UUID matrixId = UUID.randomUUID();
        ExamMatrix source = savedMatrix(matrixId, otherTeacher.getId(), ContentVisibility.PUBLIC);
        when(examMatrixRepository.findByIdAndStatusNot(matrixId, ExamMatrixStatus.DELETED))
                .thenReturn(Optional.of(source));
        when(numericIdGenerator.nextId(NumericIdSequence.EXAM_MATRIX)).thenReturn(22L);
        when(examMatrixRepository.save(any(ExamMatrix.class))).thenAnswer(inv -> {
            ExamMatrix m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId(UUID.randomUUID());
            }
            return m;
        });

        ExamMatrixResponse cloned = service.cloneMatrix(matrixId, teacher);
        assertThat(cloned.numericId()).isEqualTo(22L);
        assertThat(cloned.title()).endsWith("(Copy)");
        assertThat(cloned.visibility()).isEqualTo(ContentVisibility.PRIVATE);
        assertThat(cloned.ownerId()).isEqualTo(teacher.getId());

        service.deleteMatrix(matrixId, otherTeacher);
        assertThat(source.getStatus()).isEqualTo(ExamMatrixStatus.DELETED);
        assertThat(source.getDeletedAt()).isNotNull();
    }

    @Test
    void generateFromSavedMatrix_callsCreateExamFromMatrixAndClearsTotalPointsOnBestEffortShortage() {
        UUID matrixId = UUID.randomUUID();
        ExamMatrix matrix = ExamMatrix.builder()
                .numericId(5L)
                .title("Ma trận đề HK1")
                .subject("Toán")
                .grade("12")
                .language("vi")
                .durationMinutes(90)
                .totalPoints(BigDecimal.TEN)
                .sections(List.of(new MatrixSectionDefinition(
                        "Phần I", "Trắc nghiệm", null, BigDecimal.TEN, false, false, false,
                        List.of(
                                new MatrixCellDefinition(MatrixItemKind.SINGLE_QUESTION, 2, null, true, true,
                                        QuestionDifficulty.RECOGNITION, null, null, false, false,
                                        null, null, null, null, BigDecimal.ONE, null),
                                new MatrixCellDefinition(MatrixItemKind.QUESTION_GROUP, 1, null, true, true,
                                        null, null, null, false, false,
                                        2, 3, null, null, BigDecimal.valueOf(2), null)
                        )
                )))
                .status(ExamMatrixStatus.ACTIVE)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(teacher.getId())
                .build();
        matrix.setId(matrixId);

        when(examMatrixRepository.findByIdAndStatusNot(matrixId, ExamMatrixStatus.DELETED))
                .thenReturn(Optional.of(matrix));

        SingleQuestionCandidate q1 = new SingleQuestionCandidate(
                UUID.randomUUID(), 1L, QuestionType.SINGLE_CHOICE, 1, null, "Toán", "12",
                teacher.getId(), ContentVisibility.PRIVATE, BigDecimal.ONE, true, true, Set.of()
        );
        GroupCandidate g1 = new GroupCandidate(
                UUID.randomUUID(), 2L, null, "Toán", "12", teacher.getId(), ContentVisibility.PRIVATE,
                null, Set.of(), List.of(UUID.randomUUID(), UUID.randomUUID()), 2,
                Set.of(QuestionType.SINGLE_CHOICE), List.of(2, 2), Map.of(2, 2), 2.0, 2, true, true
        );
        when(candidateQueryRepository.findSingleQuestionCandidates(eq(teacher.getId()), eq(false), any()))
                .thenReturn(List.of(q1));
        when(candidateQueryRepository.findQuestionGroupCandidates(eq(teacher.getId()), eq(false), any()))
                .thenReturn(List.of(g1));

        UUID examId = UUID.randomUUID();
        when(examService.createExamFromMatrix(any(CreateExamRequest.class), eq(matrixId), eq(teacher)))
                .thenReturn(new ExamFullResponse(
                        examId, 100L, "Đề sinh", "Toán", "12", null, "201", null, null, "vi",
                        90, BigDecimal.valueOf(3), 3, null, null, null, null, matrixId, true, true,
                        ExamStatus.DRAFT, ContentVisibility.PRIVATE, teacher.getId(), 0L,
                        List.of(), Instant.now(), Instant.now()
                ));

        GenerateFromSavedMatrixRequest req = new GenerateFromSavedMatrixRequest(
                "Đề sinh", "201", null, null, null, 777L,
                MatrixShortagePolicy.BEST_EFFORT, null, null, null, ContentVisibility.PRIVATE
        );

        GeneratedExamFromMatrixResponse resp = service.generateFromSavedMatrix(matrixId, req, teacher);
        assertThat(resp.seed()).isEqualTo(777L);
        assertThat(resp.exam().sourceMatrixId()).isEqualTo(matrixId);
        assertThat(resp.warnings()).hasSizeGreaterThanOrEqualTo(2);

        ArgumentCaptor<CreateExamRequest> captor = ArgumentCaptor.forClass(CreateExamRequest.class);
        verify(examService).createExamFromMatrix(captor.capture(), eq(matrixId), eq(teacher));
        CreateExamRequest sent = captor.getValue();
        assertThat(sent.totalPoints()).isNull();
        assertThat(sent.sections().get(0).items()).hasSize(2);
        assertThat(sent.sections().get(0).items().get(0).mode()).isEqualTo(ExamItemSourceMode.EXISTING_QUESTION);
        assertThat(sent.sections().get(0).items().get(1).mode()).isEqualTo(ExamItemSourceMode.EXISTING_QUESTION_GROUP);
    }

    private ExamMatrix savedMatrix(UUID id, UUID ownerId, ContentVisibility visibility) {
        ExamMatrix m = ExamMatrix.builder()
                .numericId(1L)
                .title("Ma trận gốc")
                .subject("Toán")
                .grade("12")
                .language("vi")
                .sections(List.of(new MatrixSectionDefinition(
                        "Phần I", "Phần 1", null, null, false, false, false,
                        List.of(new MatrixCellDefinition(MatrixItemKind.SINGLE_QUESTION, 1, null, true, true,
                                null, null, null, false, false, null, null, null, null, null, null))
                )))
                .status(ExamMatrixStatus.ACTIVE)
                .visibility(visibility)
                .ownerId(ownerId)
                .build();
        m.setId(id);
        return m;
    }

    private UserPrincipal principal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase() + "_" + UUID.randomUUID().toString().substring(0, 6))
                .email(UUID.randomUUID() + "@exam.local")
                .passwordHash("hash")
                .fullName("Test " + role.name())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
