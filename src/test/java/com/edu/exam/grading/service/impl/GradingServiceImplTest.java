package com.edu.exam.grading.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptAutoGrader;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.grading.dto.GradeAnswerRequest;
import com.edu.exam.grading.dto.GradingAttemptDetailResponse;
import com.edu.exam.grading.dto.GradingQueueItemResponse;
import com.edu.exam.grading.dto.QuestionGradingEntryResponse;
import com.edu.exam.grading.entity.GradingAdjustment;
import com.edu.exam.grading.repository.GradingAdjustmentRepository;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class GradingServiceImplTest {

    @Mock private ExamAttemptRepository attemptRepository;
    @Mock private AttemptAnswerRepository answerRepository;
    @Mock private GradingAdjustmentRepository adjustmentRepository;
    @Mock private ExamSessionRepository sessionRepository;
    @Mock private ExamSessionAccessProvider sessionAccessProvider;
    @Mock private ClassroomMembershipProvider classroomMembershipProvider;
    @Mock private UserRepository userRepository;
    @Mock private AttemptPaperBuilder paperBuilder;
    @Mock private AttemptAutoGrader autoGrader;
    @Mock private ContentBlockService contentBlockService;

    @InjectMocks private GradingServiceImpl service;

    @Test
    void gradeAnswer_withRubric_recordsAdjustmentAndCompletesAttempt() {
        UUID teacherId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID qEssayId = UUID.randomUUID();
        UUID aEssayId = UUID.randomUUID();
        UUID qMcId = UUID.randomUUID();
        UUID aMcId = UUID.randomUUID();

        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder().title("Giữa kỳ").ownerId(teacherId).build();
        session.setId(sessionId);

        SnapshotQuestion essayQ = new SnapshotQuestion(
                qEssayId, 1L, 1, QuestionType.ESSAY,
                List.of(new TextBlock("Chứng minh")),
                new QuestionPayload.EssayPayload(
                        List.of(),
                        List.of(
                                new EssayRubricItem(List.of(new TextBlock("Ý 1")), new BigDecimal("2.00")),
                                new EssayRubricItem(List.of(new TextBlock("Ý 2")), new BigDecimal("3.00"))
                        ),
                        null
                ),
                null, null, null, 2, new BigDecimal("5.00")
        );
        ExamSnapshot snapshot = new ExamSnapshot(
                UUID.randomUUID(), 1L, "Đề giữa kỳ", "Toán", "12", 45,
                new BigDecimal("6.00"), 2, List.of(), List.of(),
                List.of(new SnapshotSection(
                        UUID.randomUUID(), 0, "I", "Tự luận", List.of(), new BigDecimal("5.00"),
                        List.of(new SnapshotItem(UUID.randomUUID(), 0, "QUESTION", "1", null, essayQ, null))
                )),
                Instant.now()
        );

        ExamAttempt attempt = ExamAttempt.builder()
                .numericId(10L)
                .mode(AttemptMode.EXAM_SESSION)
                .examId(snapshot.examId())
                .examSessionId(sessionId)
                .studentId(studentId)
                .status(AttemptStatus.PENDING_MANUAL_GRADING)
                .gradingStatus(AttemptGradingStatus.PENDING_MANUAL)
                .maxScore(new BigDecimal("6.00"))
                .paperSnapshot(snapshot)
                .build();
        attempt.setId(attemptId);

        AttemptAnswer essayAnswer = AttemptAnswer.builder()
                .attemptId(attemptId)
                .questionId(qEssayId)
                .questionOrder(1)
                .questionType(QuestionType.ESSAY)
                .maxPoints(new BigDecimal("5.00"))
                .gradingStatus(AnswerGradingStatus.PENDING_MANUAL)
                .build();
        essayAnswer.setId(aEssayId);

        AttemptAnswer mcAnswer = AttemptAnswer.builder()
                .attemptId(attemptId)
                .questionId(qMcId)
                .questionOrder(2)
                .questionType(QuestionType.SINGLE_CHOICE)
                .maxPoints(new BigDecimal("1.00"))
                .autoScore(new BigDecimal("1.00"))
                .finalScore(new BigDecimal("1.00"))
                .correct(true)
                .gradingStatus(AnswerGradingStatus.AUTO_GRADED)
                .build();
        mcAnswer.setId(aMcId);

        when(attemptRepository.findByIdAndDeletedAtIsNull(attemptId)).thenReturn(Optional.of(attempt));
        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(answerRepository.findByIdAndAttemptId(aEssayId, attemptId)).thenReturn(Optional.of(essayAnswer));
        when(paperBuilder.flattenQuestions(snapshot)).thenReturn(List.of(essayQ));
        when(contentBlockService.normalizeAndValidateSingle(any(), anyBoolean(), any(), any()))
                .thenReturn(List.of(new TextBlock("Làm tốt")));
        when(answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId))
                .thenReturn(List.of(essayAnswer, mcAnswer));
        when(contentBlockService.resolveUrls(any())).thenReturn(Map.of());
        when(userRepository.findById(studentId)).thenReturn(Optional.of(User.builder()
                .username("hs1").fullName("Nguyễn Văn A").email("a@edu.vn")
                .passwordHash("h").role(UserRole.STUDENT).status(UserStatus.ACTIVE).build()));

        GradeAnswerRequest req = new GradeAnswerRequest(
                new BigDecimal("4.50"),
                List.of(
                        new RubricScoreItem(0, new BigDecimal("2.00"), "Đủ ý"),
                        new RubricScoreItem(1, new BigDecimal("2.50"), "Thiếu kết luận")
                ),
                List.of(new TextBlock("Làm tốt")),
                "Chấm lần đầu"
        );

        GradingAttemptDetailResponse res = service.gradeAnswer(attemptId, aEssayId, req, teacher);

        assertThat(res.status()).isEqualTo(AttemptStatus.GRADED);
        assertThat(res.gradingStatus()).isEqualTo(AttemptGradingStatus.COMPLETED);
        assertThat(res.autoScore()).isEqualByComparingTo("1.00");
        assertThat(res.manualScore()).isEqualByComparingTo("4.50");
        assertThat(res.totalScore()).isEqualByComparingTo("5.50");

        ArgumentCaptor<GradingAdjustment> adjCaptor = ArgumentCaptor.forClass(GradingAdjustment.class);
        verify(adjustmentRepository).save(adjCaptor.capture());
        assertThat(adjCaptor.getValue().getPreviousScore()).isNull();
        assertThat(adjCaptor.getValue().getNewScore()).isEqualByComparingTo("4.50");
        assertThat(adjCaptor.getValue().getReason()).isEqualTo("Chấm lần đầu");
    }

    @Test
    void gradeAnswer_rubricSumMismatch_throwsInvalidScore() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID answerId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();

        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder().ownerId(teacherId).build();
        session.setId(sessionId);

        ExamAttempt attempt = ExamAttempt.builder()
                .examSessionId(sessionId)
                .status(AttemptStatus.PENDING_MANUAL_GRADING)
                .build();
        attempt.setId(attemptId);

        AttemptAnswer answer = AttemptAnswer.builder()
                .attemptId(attemptId)
                .questionId(questionId)
                .maxPoints(new BigDecimal("5.00"))
                .build();
        answer.setId(answerId);

        when(attemptRepository.findByIdAndDeletedAtIsNull(attemptId)).thenReturn(Optional.of(attempt));
        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(answerRepository.findByIdAndAttemptId(answerId, attemptId)).thenReturn(Optional.of(answer));

        GradeAnswerRequest req = new GradeAnswerRequest(
                new BigDecimal("4.00"),
                List.of(new RubricScoreItem(0, new BigDecimal("3.00"), "Lệch tổng")),
                null,
                null
        );

        assertThatThrownBy(() -> service.gradeAnswer(attemptId, answerId, req, teacher))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(ErrorCode.GRADING_INVALID_SCORE);
    }

    @Test
    void listGradingQueue_teacherWithZeroManagedSessions_returnsEmptyPage() {
        UserPrincipal teacher = principal(UUID.randomUUID(), UserRole.TEACHER);
        when(classroomMembershipProvider.findActiveClassroomIdsByUser(teacher.getId())).thenReturn(List.of());
        when(sessionRepository.findAll(any(Specification.class))).thenReturn(List.of());

        PageResponse<GradingQueueItemResponse> page = service.listGradingQueue(
                null, null, null, PageRequest.of(0, 10), teacher
        );

        assertThat(page.getItems()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
    }

    @Test
    void listQuestionResponsesForGrading_anonymous_masksStudentIdentity() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID answerId = UUID.randomUUID();

        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder().ownerId(teacherId).build();
        session.setId(sessionId);

        ExamAttempt attempt = ExamAttempt.builder()
                .examSessionId(sessionId)
                .studentId(studentId)
                .status(AttemptStatus.PENDING_MANUAL_GRADING)
                .submittedAt(Instant.now())
                .build();
        attempt.setId(attemptId);

        AttemptAnswer answer = AttemptAnswer.builder()
                .attemptId(attemptId)
                .questionId(questionId)
                .maxPoints(new BigDecimal("2.00"))
                .gradingStatus(AnswerGradingStatus.PENDING_MANUAL)
                .build();
        answer.setId(answerId);

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId))
                .thenReturn(List.of(attempt));
        when(answerRepository.findByAttemptIdInAndQuestionId(any(), any())).thenReturn(List.of(answer));
        when(contentBlockService.resolveUrls(any())).thenReturn(Map.of());

        List<QuestionGradingEntryResponse> result = service.listQuestionResponsesForGrading(
                sessionId, questionId, true, teacher
        );

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().studentId()).isNull();
        assertThat(result.getFirst().studentDisplayLabel()).isEqualTo("Thí sinh #1");
    }

    @Test
    void publishSessionGrades_publishesOnlyReadyAttempts() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder().ownerId(teacherId).build();
        session.setId(sessionId);

        ExamAttempt graded = ExamAttempt.builder()
                .status(AttemptStatus.GRADED).gradingStatus(AttemptGradingStatus.COMPLETED).build();
        ExamAttempt pending = ExamAttempt.builder()
                .status(AttemptStatus.PENDING_MANUAL_GRADING).gradingStatus(AttemptGradingStatus.PENDING_MANUAL).build();
        ExamAttempt alreadyPublished = ExamAttempt.builder()
                .status(AttemptStatus.AUTO_GRADED).gradingStatus(AttemptGradingStatus.PUBLISHED).build();

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId))
                .thenReturn(List.of(graded, pending, alreadyPublished));

        Map<String, Integer> result = service.publishSessionGrades(sessionId, teacher);

        assertThat(result.get("publishedCount")).isEqualTo(1);
        assertThat(graded.getGradingStatus()).isEqualTo(AttemptGradingStatus.PUBLISHED);
        assertThat(pending.getGradingStatus()).isEqualTo(AttemptGradingStatus.PENDING_MANUAL);
    }

    private UserPrincipal principal(UUID id, UserRole role) {
        User u = User.builder()
                .username(role.name().toLowerCase())
                .email(role.name().toLowerCase() + "@edu.vn")
                .passwordHash("h")
                .fullName("Test " + role.name())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        u.setId(id);
        return UserPrincipal.from(u);
    }
}
