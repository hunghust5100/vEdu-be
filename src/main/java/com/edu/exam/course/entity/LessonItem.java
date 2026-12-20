package com.edu.exam.course.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.course.model.PracticeItemConfig;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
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
@Table(name = "lesson_items")
public class LessonItem extends BaseUuidEntity {

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 30)
    private LessonItemType itemType;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Builder.Default
    @Column(name = "order_index", nullable = false)
    private int orderIndex = 0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_blocks", columnDefinition = "jsonb")
    private List<ContentBlock> contentBlocks;

    @Column(name = "file_id")
    private UUID fileId;

    @Column(name = "exam_id")
    private UUID examId;

    @Column(name = "exam_session_id")
    private UUID examSessionId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "practice_config", columnDefinition = "jsonb")
    private PracticeItemConfig practiceConfig;

    @Builder.Default
    @Column(name = "is_required", nullable = false)
    private boolean required = true;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
