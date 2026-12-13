package com.edu.exam.comment.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.user.entity.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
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
 * Thực thể bình luận hỏi đáp gắn trên từng câu hỏi (hỗ trợ thread 2 cấp, đính kèm ảnh,
 * badge vai trò, đánh dấu trả lời chính thức & giải đáp, tuyệt đối không dùng khóa ngoại).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "question_comments",
        indexes = {
                @Index(name = "idx_qcomments_question_parent", columnList = "question_id, parent_id, status"),
                @Index(name = "idx_qcomments_author_id", columnList = "author_id"),
                @Index(name = "idx_qcomments_inbox", columnList = "status, parent_id, is_resolved, created_at")
        }
)
public class QuestionComment extends BaseUuidEntity {

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "author_role", nullable = false, length = 20)
    private UserRole authorRole;

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attachments", columnDefinition = "jsonb")
    private List<ContentBlock> attachments;

    @Builder.Default
    @Column(name = "is_official_answer", nullable = false)
    private boolean officialAnswer = false;

    @Builder.Default
    @Column(name = "is_resolved", nullable = false)
    private boolean resolved = false;

    @Builder.Default
    @Column(name = "is_pinned", nullable = false)
    private boolean pinned = false;

    @Builder.Default
    @Column(name = "reply_count", nullable = false)
    private int replyCount = 0;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CommentStatus status = CommentStatus.ACTIVE;

    @Column(name = "edited_at")
    private Instant editedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
