package com.edu.exam.grading.entity;

import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Nhật ký chấm / điều chỉnh điểm / phúc khảo (append-only audit trail).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "grading_adjustments",
        indexes = {
                @Index(name = "idx_grading_adjustments_attempt_id", columnList = "attempt_id, created_at"),
                @Index(name = "idx_grading_adjustments_answer_id", columnList = "attempt_answer_id, created_at")
        }
)
public class GradingAdjustment extends BaseUuidEntity {

    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;

    @Column(name = "attempt_answer_id", nullable = false)
    private UUID attemptAnswerId;

    @Column(name = "previous_score", precision = 8, scale = 2)
    private BigDecimal previousScore;

    @Column(name = "new_score", nullable = false, precision = 8, scale = 2)
    private BigDecimal newScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "rubric_scores", columnDefinition = "jsonb")
    private List<RubricScoreItem> rubricScores;

    @Column(name = "reason", columnDefinition = "text")
    private String reason;

    @Column(name = "graded_by", nullable = false)
    private UUID gradedBy;
}
