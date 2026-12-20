package com.edu.exam.grading.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.grading.dto.ClassroomGradebookResponse;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse;
import com.edu.exam.grading.dto.ScoreboardResponse;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LearningAnalyticsServiceImplTest {

    @Mock private ExamSessionAccessProvider sessionAccessProvider;
    @Mock private ClassroomMembershipProvider classroomMembershipProvider;
    @Mock private ExamAttemptRepository attemptRepository;
    @Mock private AttemptAnswerRepository answerRepository;
    @Mock private TopicService topicService;
    @Mock private UserRepository userRepository;
    @Mock private AttemptPaperBuilder paperBuilder;

    @InjectMocks private LearningAnalyticsServiceImpl service;

    @Test
    void getScoreboard_aggregatesByHighestAndSortsDesc() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID student1 = UUID.randomUUID();
        UUID student2 = UUID.randomUUID();

        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder()
                .title("Kiểm tra 15p")
                .ownerId(teacherId)
                .scoreAggregation(ScoreAggregationPolicy.HIGHEST)
                .examSnapshot(new ExamSnapshot(
                        UUID.randomUUID(), 1L, "Đề", "Toán", "12", 15,
                        BigDecimal.TEN, 10, List.of(), List.of(), List.of(), Instant.now()
                ))
                .build();
        session.setId(sessionId);

        ExamAttempt s1a1 = attempt(sessionId, student1, "6.00", "10.00", 1, AttemptStatus.AUTO_GRADED);
        ExamAttempt s1a2 = attempt(sessionId, student1, "8.50", "10.00", 2, AttemptStatus.AUTO_GRADED);
        ExamAttempt s2a1 = attempt(sessionId, student2, "9.00", "10.00", 1, AttemptStatus.GRADED);

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId))
                .thenReturn(List.of(s1a2, s1a1, s2a1));
        when(userRepository.findAllById(any())).thenReturn(List.of(
                user(student1, "hs1", "HS Một"),
                user(student2, "hs2", "HS Hai")
        ));

        ScoreboardResponse sb = service.getScoreboard(sessionId, teacher);

        assertThat(sb.totalParticipants()).isEqualTo(2);
        assertThat(sb.rows().get(0).studentId()).isEqualTo(student2);
        assertThat(sb.rows().get(0).aggregatedScore()).isEqualByComparingTo("9.00");
        assertThat(sb.rows().get(1).studentId()).isEqualTo(student1);
        assertThat(sb.rows().get(1).aggregatedScore()).isEqualByComparingTo("8.50");
        assertThat(sb.rows().get(1).attemptCount()).isEqualTo(2);
    }

    @Test
    void getExamSessionAnalytics_emptyAttempts_shortCircuitsItemAnalysis() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder().title("Kỳ trống").ownerId(teacherId).build();
        session.setId(sessionId);

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId))
                .thenReturn(List.of());

        ExamSessionAnalyticsResponse analytics = service.getExamSessionAnalytics(sessionId, teacher);

        assertThat(analytics.totalAttempts()).isZero();
        assertThat(analytics.itemAnalysis()).isEmpty();
        verify(answerRepository, never()).aggregateItemAnalysis(any());
    }

    @Test
    void getExamSessionAnalytics_computesStatsAndHistogram() {
        UUID teacherId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession session = ExamSession.builder()
                .title("Kỳ thi")
                .ownerId(teacherId)
                .examSnapshot(new ExamSnapshot(
                        UUID.randomUUID(), 1L, "Đề", "Toán", "12", 45,
                        BigDecimal.TEN, 10, List.of(), List.of(), List.of(), Instant.now()
                ))
                .build();
        session.setId(sessionId);

        List<ExamAttempt> attempts = List.of(
                attempt(sessionId, UUID.randomUUID(), "1.50", "10.00", 1, AttemptStatus.AUTO_GRADED),
                attempt(sessionId, UUID.randomUUID(), "5.00", "10.00", 1, AttemptStatus.AUTO_GRADED),
                attempt(sessionId, UUID.randomUUID(), "7.00", "10.00", 1, AttemptStatus.AUTO_GRADED),
                attempt(sessionId, UUID.randomUUID(), "10.00", "10.00", 1, AttemptStatus.AUTO_GRADED)
        );

        when(sessionAccessProvider.requireNonDeletedSession(sessionId)).thenReturn(session);
        when(sessionAccessProvider.isManager(session, teacher)).thenReturn(true);
        when(attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId))
                .thenReturn(attempts);
        when(answerRepository.aggregateItemAnalysis(any())).thenReturn(List.of());

        ExamSessionAnalyticsResponse analytics = service.getExamSessionAnalytics(sessionId, teacher);

        assertThat(analytics.minScore()).isEqualByComparingTo("1.50");
        assertThat(analytics.maxScore()).isEqualByComparingTo("10.00");
        assertThat(analytics.averageScore()).isEqualByComparingTo("5.88");
        assertThat(analytics.medianScore()).isEqualByComparingTo("6.00");
        assertThat(analytics.histogram()).hasSize(5);
        assertThat(analytics.histogram().get(0).count()).isEqualTo(1);
        assertThat(analytics.histogram().get(2).count()).isEqualTo(1);
        assertThat(analytics.histogram().get(3).count()).isEqualTo(1);
        assertThat(analytics.histogram().get(4).count()).isEqualTo(1);
    }

    @Test
    void getClassroomGradebook_computesAveragePercent() {
        UUID teacherId = UUID.randomUUID();
        UUID classroomId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID s1Id = UUID.randomUUID();

        UserPrincipal teacher = principal(teacherId, UserRole.TEACHER);
        ExamSession s1 = ExamSession.builder()
                .title("Kỳ 1")
                .scoreAggregation(ScoreAggregationPolicy.HIGHEST)
                .examSnapshot(new ExamSnapshot(
                        UUID.randomUUID(), 1L, "Đề 1", "Toán", "12", 15,
                        BigDecimal.TEN, 10, List.of(), List.of(), List.of(), Instant.now()
                ))
                .build();
        s1.setId(s1Id);
        s1.setNumericId(1L);

        when(classroomMembershipProvider.isTeacherOrOwner(classroomId, teacherId)).thenReturn(true);
        when(sessionAccessProvider.findSessionsByClassroom(classroomId)).thenReturn(List.of(s1));
        when(classroomMembershipProvider.findActiveStudentIds(classroomId)).thenReturn(List.of(studentId));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(studentId, "hs1", "HS Một")));
        when(attemptRepository.findByExamSessionIdInAndDeletedAtIsNull(any()))
                .thenReturn(List.of(attempt(s1Id, studentId, "8.00", "10.00", 1, AttemptStatus.AUTO_GRADED)));

        ClassroomGradebookResponse gb = service.getClassroomGradebook(classroomId, teacher);

        assertThat(gb.sessions()).hasSize(1);
        assertThat(gb.students()).hasSize(1);
        assertThat(gb.students().getFirst().scoresBySessionId().get(s1Id)).isEqualByComparingTo("8.00");
        assertThat(gb.students().getFirst().averagePercent()).isEqualByComparingTo("80.00");
    }

    private ExamAttempt attempt(UUID sessionId, UUID studentId, String score, String max, int num, AttemptStatus status) {
        ExamAttempt a = ExamAttempt.builder()
                .examSessionId(sessionId)
                .studentId(studentId)
                .totalScore(new BigDecimal(score))
                .maxScore(new BigDecimal(max))
                .attemptNumber(num)
                .status(status)
                .gradingStatus(AttemptGradingStatus.COMPLETED)
                .submittedAt(Instant.now())
                .build();
        a.setId(UUID.randomUUID());
        return a;
    }

    private User user(UUID id, String username, String fullName) {
        User u = User.builder()
                .username(username).email(username + "@edu.vn").passwordHash("h")
                .fullName(fullName).role(UserRole.STUDENT).status(UserStatus.ACTIVE).build();
        u.setId(id);
        return u;
    }

    private UserPrincipal principal(UUID id, UserRole role) {
        User u = user(id, role.name().toLowerCase(), "Test " + role.name());
        u.setRole(role);
        return UserPrincipal.from(u);
    }
}
