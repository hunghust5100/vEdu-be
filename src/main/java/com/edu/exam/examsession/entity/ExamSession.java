package com.edu.exam.examsession.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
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
        name = "exam_sessions",
        indexes = {
                @Index(name = "idx_exam_sessions_owner_id", columnList = "owner_id"),
                @Index(name = "idx_exam_sessions_exam_id", columnList = "exam_id"),
                @Index(name = "idx_exam_sessions_classroom_status", columnList = "classroom_id, status"),
                @Index(name = "idx_exam_sessions_course_lesson", columnList = "course_id, lesson_id"),
                @Index(name = "idx_exam_sessions_scope_status", columnList = "scope_type, status")
        }
)
public class ExamSession extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 30)
    private ExamSessionScopeType scopeType;

    @Column(name = "classroom_id")
    private UUID classroomId;

    @Column(name = "course_id")
    private UUID courseId;

    @Column(name = "lesson_id")
    private UUID lessonId;

    @Column(name = "open_at")
    private Instant openAt;

    @Column(name = "close_at")
    private Instant closeAt;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Builder.Default
    @Column(name = "late_grace_seconds", nullable = false)
    private int lateGraceSeconds = 30;

    @Builder.Default
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 1;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "score_aggregation", nullable = false, length = 20)
    private ScoreAggregationPolicy scoreAggregation = ScoreAggregationPolicy.HIGHEST;

    @Builder.Default
    @Column(name = "shuffle_questions", nullable = false)
    private boolean shuffleQuestions = false;

    @Builder.Default
    @Column(name = "shuffle_options", nullable = false)
    private boolean shuffleOptions = false;

    @Column(name = "access_password_hash", length = 255)
    private String accessPasswordHash;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_visibility_policy", columnDefinition = "jsonb")
    private ResultVisibilityPolicy resultVisibilityPolicy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "grading_policy", columnDefinition = "jsonb")
    private GradingPolicy gradingPolicy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "exam_snapshot", columnDefinition = "jsonb")
    private ExamSnapshot examSnapshot;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ExamSessionStatus status = ExamSessionStatus.DRAFT;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
