package com.edu.exam.attempt.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.attempt.dto.StartSessionAttemptRequest;
import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.AttemptEventLogRepository;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptAutoGrader;
import com.edu.exam.attempt.service.AttemptCompletionHook;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.attempt.service.AttemptPaperSanitizer;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import com.edu.exam.examsession.model.ResultVisibilityWhen;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.examsession.service.ExamSnapshotBuilder;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

@ExtendWith(MockitoExtension.class)
class AttemptServiceImplTest {

    @Mock private ExamAttemptRepository attemptRepository;
    @Mock private AttemptAnswerRepository answerRepository;
    @Mock private AttemptEventLogRepository eventLogRepository;
    @Mock private ExamRepository examRepository;
    @Mock private ExamSessionAccessProvider sessionAccessProvider;
    @Mock private ExamSnapshotBuilder snapshotBuilder;
    @Mock private ObjectProvider<AttemptAutoGrader> autoGraderProvider;
    @Mock private AttemptAutoGrader autoGrader;
    @Mock private AttemptCompletionHook completionHook;
    @Mock private FileStorageService fileStorageService;
    @Mock private ContentBlockService contentBlockService;
    @Mock private NumericIdGenerator numericIdGenerator;

    private AttemptServiceImpl service;

    @BeforeEach
    void setUp() {
        AttemptPaperBuilder paperBuilder = new AttemptPaperBuilder();
        AttemptPaperSanitizer paperSanitizer = new AttemptPaperSanitizer(contentBlockService);
        service = new AttemptServiceImpl(
                attemptRepository, answerRepository, eventLogRepository, examRepository,
                sessionAccessProvider, snapshotBuilder, paperBuilder, paperSanitizer,
                autoGraderProvider, List.of(), List.of(completionHook),
                fileStorageService, contentBlockService, numericIdGenerator
        );
    }

    @Test
    void startSessionAttempt_rejectsWrongPassword() {
        UUID sessionId = UUID.randomUUID();
        UserPrincipal student = principal(UserRole.STUDENT, "hs1");
        ExamSession session = ExamSession.builder()
                .numericId(1L).examId(UUID.randomUUID()).scopeType(ExamSessionScopeType.PUBLIC)
                .status(ExamSessionStatus.PUBLISHED).durationMinutes(30).maxAttempts(1)
                .accessPasswordHash("$2a$hash").build();
        session.setId(sessionId);

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, student)).thenReturn(false);
        when(sessionAccessProvider.canStudentAccessSession(session, student.getId())).thenReturn(true);
        when(attemptRepository.findFirstByExamSessionIdAndStudentIdAndStatusAndDeletedAtIsNullOrderByStartedAtDesc(
                sessionId, student.getId(), AttemptStatus.IN_PROGRESS
        )).thenReturn(Optional.empty());
        when(sessionAccessProvider.verifyPasswordIfRequired(session, "wrong")).thenReturn(false);

        assertThatThrownBy(() -> service.startSessionAttempt(sessionId, new StartSessionAttemptRequest("wrong", null, null), student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.EXAM_SESSION_PASSWORD_INVALID);
    }

    @Test
    void submitAttempt_isIdempotentAndHidesResultWhenManualPublishNotReleased() {
        UUID attemptId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID qId = UUID.randomUUID();
        UserPrincipal student = principal(UserRole.STUDENT, "hs1");

        SnapshotQuestion sq = new SnapshotQuestion(
                qId, 1L, 1, QuestionType.SINGLE_CHOICE,
                List.of(new ContentBlock.TextBlock("1+1=?")), null,
                new QuestionAnswer.SingleChoiceAnswer("A"), null, null, 1, BigDecimal.ONE
        );
        ExamSnapshot snap = new ExamSnapshot(
                UUID.randomUUID(), 1L, "Thi giữa kỳ", "Toán", "12", 30, BigDecimal.ONE, 1, null, null,
                List.of(new SnapshotSection(UUID.randomUUID(), 0, "I", null, null, BigDecimal.ONE,
                        List.of(new SnapshotItem(UUID.randomUUID(), 0, "QUESTION", "1", null, sq, null)))),
                Instant.now()
        );
        ExamAttempt attempt = ExamAttempt.builder()
                .numericId(1L).mode(AttemptMode.EXAM_SESSION).examId(snap.examId())
                .examSessionId(sessionId).studentId(student.getId())
                .status(AttemptStatus.AUTO_GRADED).gradingStatus(AttemptGradingStatus.AUTO_GRADED)
                .startedAt(Instant.now()).paperSnapshot(snap)
                .totalScore(BigDecimal.ONE).maxScore(BigDecimal.ONE).build();
        attempt.setId(attemptId);

        ExamSession session = ExamSession.builder()
                .numericId(1L).status(ExamSessionStatus.PUBLISHED)
                .resultVisibilityPolicy(new ResultVisibilityPolicy(ResultVisibilityWhen.MANUAL_PUBLISH, true, true, true, true))
                .build();
        session.setId(sessionId);

        when(attemptRepository.findByIdAndDeletedAtIsNull(attemptId)).thenReturn(Optional.of(attempt));
        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, student)).thenReturn(false);

        // submitAttempt không ném ngoại lệ (tránh rollback transaction), chỉ trả biên lai ẩn điểm
        var receipt = service.submitAttempt(attemptId, student);
        assertThat(receipt.scoreVisible()).isFalse();
        assertThat(receipt.totalScore()).isNull();
        assertThat(receipt.answers()).isEmpty();

        // getAttemptResult chặn học sinh xem khi chưa công bố
        assertThatThrownBy(() -> service.getAttemptResult(attemptId, student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.GRADING_RESULT_HIDDEN);

        // Khi GV đã publish thì trả kết quả bình thường
        attempt.setGradingStatus(AttemptGradingStatus.PUBLISHED);
        AttemptAnswer ans = AttemptAnswer.builder()
                .attemptId(attemptId).questionId(qId).questionOrder(1).questionType(QuestionType.SINGLE_CHOICE)
                .maxPoints(BigDecimal.ONE).finalScore(BigDecimal.ONE).correct(true)
                .gradingStatus(AnswerGradingStatus.AUTO_GRADED).build();
        when(answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId)).thenReturn(List.of(ans));

        var result = service.getAttemptResult(attemptId, student);
        assertThat(result.totalScore()).isEqualByComparingTo("1.00");
        assertThat(result.answers()).hasSize(1);
        verify(attemptRepository, org.mockito.Mockito.never()).markSubmittedIfInProgress(eq(attemptId), any(), eq(0));
    }

    private UserPrincipal principal(UserRole role, String username) {
        User user = User.builder()
                .username(username).email(username + "@vedu.vn").passwordHash("hash")
                .fullName("Test " + username).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
