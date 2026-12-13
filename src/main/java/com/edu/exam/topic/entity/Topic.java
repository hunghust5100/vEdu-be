package com.edu.exam.topic.entity;

import com.edu.exam.common.base.BaseUuidEntity;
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

/**
 * Thực thể Topic phân tầng gộp (Cấp học + Môn học + Chuyên đề / Dạng bài), tuyệt đối không dùng khóa ngoại.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "topics",
        indexes = {
                @Index(name = "idx_topics_level_subject", columnList = "education_level, subject"),
                @Index(name = "idx_topics_parent_id", columnList = "parent_id"),
                @Index(name = "idx_topics_status", columnList = "status")
        }
)
public class Topic extends BaseUuidEntity {

    @Column(name = "code", nullable = false, unique = true, length = 140)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "education_level", nullable = false, length = 30)
    private EducationLevel educationLevel;

    @Column(name = "subject", nullable = false, length = 100)
    private String subject;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "parent_id")
    private UUID parentId;

    @Builder.Default
    @Column(name = "depth", nullable = false)
    private int depth = 0;

    @Column(name = "full_path", nullable = false, length = 500)
    private String fullPath;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Builder.Default
    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TopicStatus status = TopicStatus.ACTIVE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
