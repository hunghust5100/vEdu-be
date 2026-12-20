package com.edu.exam.course.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.course.model.LessonUnlockRule;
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
        name = "lessons",
        indexes = {
                @Index(name = "idx_lessons_chapter_status_order", columnList = "chapter_id, status, order_index"),
                @Index(name = "idx_lessons_course_status", columnList = "course_id, status")
        }
)
public class Lesson extends BaseUuidEntity {

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "chapter_id", nullable = false)
    private UUID chapterId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "summary", columnDefinition = "text")
    private String summary;

    @Builder.Default
    @Column(name = "order_index", nullable = false)
    private int orderIndex = 0;

    @Column(name = "estimated_minutes")
    private Integer estimatedMinutes;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private LessonStatus status = LessonStatus.DRAFT;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "unlock_rule", columnDefinition = "jsonb")
    private LessonUnlockRule unlockRule;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
