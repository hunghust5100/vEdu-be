package com.edu.exam.course.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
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
        name = "lesson_progress",
        indexes = {
                @Index(name = "idx_lesson_progress_course_student", columnList = "course_id, student_id"),
                @Index(name = "idx_lesson_progress_classroom_student", columnList = "classroom_id, student_id")
        }
)
public class LessonProgress extends BaseUuidEntity {

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "classroom_id", nullable = false)
    private UUID classroomId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LessonProgressStatus status = LessonProgressStatus.NOT_STARTED;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "completed_item_ids", nullable = false, columnDefinition = "jsonb")
    private List<UUID> completedItemIds = new ArrayList<>();

    @Builder.Default
    @Column(name = "completion_percent", nullable = false)
    private int completionPercent = 0;

    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
