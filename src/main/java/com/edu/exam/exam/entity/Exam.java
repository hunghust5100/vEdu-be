package com.edu.exam.exam.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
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
 * Thực thể Đề thi (khớp trường metadata chuẩn exam.schema.json, có ID số tăng dần từ 1 song song UUID,
 * tuyệt đối không dùng khóa ngoại).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "exams",
        indexes = {
                @Index(name = "idx_exams_owner_id", columnList = "owner_id"),
                @Index(name = "idx_exams_status", columnList = "status"),
                @Index(name = "idx_exams_subject_grade", columnList = "subject, grade"),
                @Index(name = "idx_exams_school_year", columnList = "school_year"),
                @Index(name = "idx_exams_source_matrix_id", columnList = "source_matrix_id")
        }
)
public class Exam extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "subject", length = 100)
    private String subject;

    @Column(name = "grade", length = 50)
    private String grade;

    @Column(name = "exam_type", length = 100)
    private String examType;

    @Column(name = "exam_code", length = 60)
    private String examCode;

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

    @Builder.Default
    @Column(name = "total_questions", nullable = false)
    private int totalQuestions = 0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "instructions", columnDefinition = "jsonb")
    private List<ContentBlock> instructions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "closing", columnDefinition = "jsonb")
    private List<ContentBlock> closing;

    @Column(name = "source_file_id")
    private UUID sourceFileId;

    @Column(name = "source_pages")
    private Integer sourcePages;

    @Column(name = "source_matrix_id")
    private UUID sourceMatrixId;

    @Builder.Default
    @Column(name = "has_answers", nullable = false)
    private boolean hasAnswers = false;

    @Builder.Default
    @Column(name = "has_solutions", nullable = false)
    private boolean hasSolutions = false;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ExamStatus status = ExamStatus.DRAFT;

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
