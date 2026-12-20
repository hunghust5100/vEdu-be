package com.edu.exam.attempt.entity;

import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.question.entity.QuestionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
        name = "attempt_answers",
        indexes = {
                @Index(name = "idx_attempt_answers_attempt_grading", columnList = "attempt_id, grading_status"),
                @Index(name = "idx_attempt_answers_question_grading", columnList = "question_id, grading_status"),
                @Index(name = "idx_attempt_answers_topic_difficulty", columnList = "topic_id, difficulty_level")
        }
)
public class AttemptAnswer extends BaseUuidEntity {

    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Builder.Default
    @Column(name = "question_order", nullable = false)
    private int questionOrder = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, length = 30)
    private QuestionType questionType;

    @Column(name = "topic_id")
    private UUID topicId;

    @Column(name = "difficulty_level")
    private Integer difficultyLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_payload", columnDefinition = "jsonb")
    private StudentResponse responsePayload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attachment_file_ids", columnDefinition = "jsonb")
    private List<UUID> attachmentFileIds;

    @Builder.Default
    @Column(name = "flagged", nullable = false)
    private boolean flagged = false;

    @Column(name = "auto_score", precision = 8, scale = 2)
    private BigDecimal autoScore;

    @Column(name = "manual_score", precision = 8, scale = 2)
    private BigDecimal manualScore;

    @Column(name = "final_score", precision = 8, scale = 2)
    private BigDecimal finalScore;

    @Builder.Default
    @Column(name = "max_points", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxPoints = BigDecimal.ZERO;

    @Column(name = "is_correct")
    private Boolean correct;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = false, length = 30)
    private AnswerGradingStatus gradingStatus = AnswerGradingStatus.UNGRADED;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "teacher_feedback", columnDefinition = "jsonb")
    private List<ContentBlock> teacherFeedback;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "rubric_scores", columnDefinition = "jsonb")
    private List<RubricScoreItem> rubricScores;

    @Column(name = "graded_by")
    private UUID gradedBy;

    @Column(name = "graded_at")
    private Instant gradedAt;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
