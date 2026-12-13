package com.edu.exam.questiongroup.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.SourceReference;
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
 * Thực thể Nhóm câu hỏi dùng chung ngữ liệu (bài đọc, đoạn nghe audio, video, hình vẽ, bảng số liệu...),
 * có ID số tăng dần từ 1 ({@code numericId}) song song với khóa chính UUID, tuyệt đối không dùng khóa ngoại.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "question_groups",
        indexes = {
                @Index(name = "idx_question_groups_owner_id", columnList = "owner_id"),
                @Index(name = "idx_question_groups_status", columnList = "status"),
                @Index(name = "idx_question_groups_subject_grade", columnList = "subject, grade"),
                @Index(name = "idx_question_groups_topic_id", columnList = "topic_id")
        }
)
public class QuestionGroup extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "label", length = 120)
    private String label;

    @Column(name = "title", length = 255)
    private String title;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "introduction", nullable = false, columnDefinition = "jsonb")
    private List<ContentBlock> introduction;

    @Column(name = "default_points", precision = 8, scale = 2)
    private BigDecimal defaultPoints;

    @Column(name = "subject", length = 100)
    private String subject;

    @Column(name = "grade", length = 50)
    private String grade;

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
    private QuestionGroupStatus status = QuestionGroupStatus.ACTIVE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    private ContentVisibility visibility = ContentVisibility.PRIVATE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_meta", columnDefinition = "jsonb")
    private SourceReference sourceMeta;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
