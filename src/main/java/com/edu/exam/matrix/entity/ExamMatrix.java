package com.edu.exam.matrix.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.dto.MatrixSectionDefinition;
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

/**
 * Thực thể mẫu Ma trận Đề thi (No-FK, Hybrid ID, JSONB sections/instructions/closing,
 * Optimistic Locking, Soft-Delete).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exam_matrices",
        indexes = {
                @Index(name = "idx_exam_matrices_owner_id", columnList = "owner_id"),
                @Index(name = "idx_exam_matrices_status", columnList = "status"),
                @Index(name = "idx_exam_matrices_subject_grade", columnList = "subject, grade")
        }
)
public class ExamMatrix extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "subject", length = 100)
    private String subject;

    @Column(name = "grade", length = 50)
    private String grade;

    @Column(name = "exam_type", length = 100)
    private String examType;

    @Column(name = "school_year", length = 50)
    private String schoolYear;

    @Column(name = "organization", length = 255)
    private String organization;

    @Builder.Default
    @Column(name = "language", nullable = false, length = 16)
    private String language = "vi";

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column(name = "total_points", precision = 8, scale = 2)
    private BigDecimal totalPoints;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "instructions", columnDefinition = "jsonb")
    private List<ContentBlock> instructions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "closing", columnDefinition = "jsonb")
    private List<ContentBlock> closing;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sections", nullable = false, columnDefinition = "jsonb")
    private List<MatrixSectionDefinition> sections;

    @Builder.Default
    @Column(name = "expected_single_questions", nullable = false)
    private int expectedSingleQuestions = 0;

    @Builder.Default
    @Column(name = "expected_group_count", nullable = false)
    private int expectedGroupCount = 0;

    @Builder.Default
    @Column(name = "expected_total_questions_min", nullable = false)
    private int expectedTotalQuestionsMin = 0;

    @Column(name = "expected_total_questions_max")
    private Integer expectedTotalQuestionsMax;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ExamMatrixStatus status = ExamMatrixStatus.ACTIVE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    private ContentVisibility visibility = ContentVisibility.PRIVATE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
