package com.edu.exam.course.entity;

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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "courses",
        indexes = {
                @Index(name = "idx_courses_classroom_status_order", columnList = "classroom_id, status, order_index"),
                @Index(name = "idx_courses_owner_id", columnList = "owner_id")
        }
)
public class Course extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "classroom_id", nullable = false)
    private UUID classroomId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "cover_file_id")
    private UUID coverFileId;

    @Builder.Default
    @Column(name = "order_index", nullable = false)
    private int orderIndex = 0;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private CourseStatus status = CourseStatus.DRAFT;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
