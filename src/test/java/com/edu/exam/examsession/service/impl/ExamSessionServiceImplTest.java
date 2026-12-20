package com.edu.exam.examsession.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.examsession.dto.CreateExamSessionRequest;
import com.edu.exam.examsession.dto.UpdateExamSessionStatusRequest;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.repository.ExamSessionAssigneeRepository;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.examsession.service.CourseContextValidator;
import com.edu.exam.examsession.service.ExamSessionAttemptStatsProvider;
import com.edu.exam.examsession.service.ExamSessionDeletionHook;
import com.edu.exam.examsession.service.ExamSnapshotBuilder;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class ExamSessionServiceImplTest {

    @Mock private ExamSessionRepository sessionRepository;
    @Mock private ExamSessionAssigneeRepository assigneeRepository;
    @Mock private ExamRepository examRepository;
    @Mock private UserRepository userRepository;
    @Mock private ClassroomMembershipProvider classroomMembershipProvider;
    @Mock private ObjectProvider<CourseContextValidator> courseContextValidatorProvider;
    @Mock private ObjectProvider<ExamSessionAttemptStatsProvider> attemptStatsProvider;
    @Mock private ExamSessionDeletionHook deletionHook;
    @Mock private ExamSnapshotBuilder snapshotBuilder;
    @Mock private NumericIdGenerator numericIdGenerator;
    @Mock private PasswordEncoder passwordEncoder;

    private ExamSessionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ExamSessionServiceImpl(
                sessionRepository, assigneeRepository, examRepository, userRepository,
                classroomMembershipProvider, courseContextValidatorProvider, attemptStatsProvider,
                List.of(deletionHook), snapshotBuilder, numericIdGenerator, passwordEncoder
        );
    }

    @Test
    void createAndPublishSession_encodesPasswordAndFreezesSnapshot() {
        UUID examId = UUID.randomUUID();
        UUID classroomId = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        Exam exam = Exam.builder()
                .numericId(1L).title("Đề Toán").status(ExamStatus.PUBLISHED)
                .visibility(ContentVisibility.PRIVATE).ownerId(teacher.getId()).build();
        exam.setId(examId);

        when(examRepository.findByIdAndStatusNot(examId, ExamStatus.DELETED)).thenReturn(Optional.of(exam));
        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, teacher.getId())).thenReturn(true);
        when(numericIdGenerator.nextId(NumericIdSequence.EXAM_SESSION)).thenReturn(1L);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(sessionRepository.save(any())).thenAnswer(inv -> {
            ExamSession s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(UUID.randomUUID());
            }
            return s;
        });

        var created = service.createSession(new CreateExamSessionRequest(
                examId, "Kiểm tra HK1", null, ExamSessionScopeType.CLASSROOM,
                classroomId, null, null, null, null, 45, 30, 2,
                ScoreAggregationPolicy.HIGHEST, true, true, "secret123", null, null
        ), teacher);

        assertThat(created.passwordRequired()).isTrue();
        assertThat(created.status()).isEqualTo(ExamSessionStatus.DRAFT);
        assertThat(created.hasSnapshot()).isFalse();

        ExamSession savedSession = ExamSession.builder()
                .numericId(1L).examId(examId).title("Kiểm tra HK1").scopeType(ExamSessionScopeType.CLASSROOM)
                .classroomId(classroomId).durationMinutes(45).status(ExamSessionStatus.DRAFT)
                .ownerId(teacher.getId()).build();
        savedSession.setId(created.id());
        ExamSnapshot snap = new ExamSnapshot(
                examId, 1L, "Đề Toán", "Toán", "12", 45, BigDecimal.TEN, 10,
                null, null, List.of(), Instant.now()
        );
        when(sessionRepository.findByIdAndStatusNot(created.id(), ExamSessionStatus.DELETED))
                .thenReturn(Optional.of(savedSession));
        when(snapshotBuilder.buildSnapshot(exam)).thenReturn(snap);

        var published = service.updateSessionStatus(
                created.id(), new UpdateExamSessionStatusRequest(ExamSessionStatus.PUBLISHED), teacher
        );
        assertThat(published.status()).isEqualTo(ExamSessionStatus.PUBLISHED);
        assertThat(published.hasSnapshot()).isTrue();
        assertThat(published.totalQuestions()).isEqualTo(10);
    }

    @Test
    void deleteSession_blocksWhenHookThrows() {
        UUID sessionId = UUID.randomUUID();
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv");
        ExamSession session = ExamSession.builder()
                .numericId(2L).title("Thi thử").scopeType(ExamSessionScopeType.PUBLIC)
                .status(ExamSessionStatus.PUBLISHED).ownerId(teacher.getId()).build();
        session.setId(sessionId);

        when(sessionRepository.findByIdAndStatusNot(sessionId, ExamSessionStatus.DELETED))
                .thenReturn(Optional.of(session));
        doThrow(new AppException(ErrorCode.EXAM_SESSION_IN_USE))
                .when(deletionHook).assertCanDeleteExamSession(sessionId);

        assertThatThrownBy(() -> service.deleteSession(sessionId, teacher))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.EXAM_SESSION_IN_USE);
        verify(sessionRepository, never()).save(any());
    }

    private UserPrincipal principal(UserRole role, String username) {
        User user = User.builder()
                .username(username).email(username + "@vedu.vn").passwordHash("hash")
                .fullName("Test " + username).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
