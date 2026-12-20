package com.edu.exam.attempt.entity;

import com.edu.exam.attempt.model.PracticeAttemptConfig;
import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.examsession.model.ExamSnapshot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exam_attempts",
        indexes = {
                @Index(name = "idx_exam_attempts_session_student_status", columnList = "exam_session_id, student_id, status"),
                @Index(name = "idx_exam_attempts_student_mode_created", columnList = "student_id, mode, created_at")
        }
)
public class ExamAttempt extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private AttemptMode mode;

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Column(name = "exam_session_id")
    private UUID examSessionId;

    @Column(name = "classroom_id")
    private UUID classroomId;

    @Column(name = "course_id")
    private UUID courseId;

    @Column(name = "lesson_id")
    private UUID lessonId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Builder.Default
    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private AttemptStatus status = AttemptStatus.IN_PROGRESS;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "shuffle_seed")
    private Long shuffleSeed;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "paper_snapshot", nullable = false, columnDefinition = "jsonb")
    private ExamSnapshot paperSnapshot;

    @Column(name = "auto_score", precision = 8, scale = 2)
    private BigDecimal autoScore;

    @Column(name = "manual_score", precision = 8, scale = 2)
    private BigDecimal manualScore;

    @Column(name = "total_score", precision = 8, scale = 2)
    private BigDecimal totalScore;

    @Builder.Default
    @Column(name = "max_score", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxScore = BigDecimal.ZERO;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = false, length = 30)
    private AttemptGradingStatus gradingStatus = AttemptGradingStatus.NOT_STARTED;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "practice_config", columnDefinition = "jsonb")
    private PracticeAttemptConfig practiceConfig;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
