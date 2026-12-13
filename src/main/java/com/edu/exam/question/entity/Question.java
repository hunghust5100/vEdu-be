package com.edu.exam.question.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.OcrFlags;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
 * Thực thể câu hỏi độc lập trong Ngân hàng Câu hỏi (hỗ trợ 7 loại câu hỏi, đa phương tiện JSONB,
 * ID số tăng dần từ 1 song song với UUID, tuyệt đối không dùng khóa ngoại).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "questions",
        indexes = {
                @Index(name = "idx_questions_type", columnList = "type"),
                @Index(name = "idx_questions_owner_id", columnList = "owner_id"),
                @Index(name = "idx_questions_status", columnList = "status"),
                @Index(name = "idx_questions_subject_grade", columnList = "subject, grade"),
                @Index(name = "idx_questions_difficulty", columnList = "difficulty"),
                @Index(name = "idx_questions_difficulty_level", columnList = "difficulty_level"),
                @Index(name = "idx_questions_topic_id", columnList = "topic_id")
        }
)
public class Question extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private QuestionType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content", nullable = false, columnDefinition = "jsonb")
    private List<ContentBlock> content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private QuestionPayload payload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answer", columnDefinition = "jsonb")
    private QuestionAnswer answer;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "solution", columnDefinition = "jsonb")
    private List<ContentBlock> solution;

    @Column(name = "default_points", precision = 8, scale = 2)
    private BigDecimal defaultPoints;

    @Column(name = "subject", length = 100)
    private String subject;

    @Column(name = "grade", length = 50)
    private String grade;

    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty", length = 30)
    private QuestionDifficulty difficulty;

    @Column(name = "difficulty_level")
    private Integer difficultyLevel;

    @Column(name = "topic_id")
    private UUID topicId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags", columnDefinition = "jsonb")
    private List<String> tags;

    @Column(name = "plain_text", columnDefinition = "text")
    private String plainText;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private QuestionStatus status = QuestionStatus.ACTIVE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    private ContentVisibility visibility = ContentVisibility.PRIVATE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_meta", columnDefinition = "jsonb")
    private SourceReference sourceMeta;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ocr_flags", columnDefinition = "jsonb")
    private OcrFlags ocrFlags;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    @PreUpdate
    private void syncDifficultyLevel() {
        this.difficultyLevel = this.difficulty != null ? this.difficulty.getLevel() : null;
    }
}
