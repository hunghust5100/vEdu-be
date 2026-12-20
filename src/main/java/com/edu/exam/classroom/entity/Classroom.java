package com.edu.exam.classroom.entity;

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
 * Thực thể Lớp học (No-FK, có Hybrid ID {@code numericId} tăng dần từ 1 song song UUID, soft-delete và optimistic locking).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "classrooms",
        indexes = {
                @Index(name = "idx_classrooms_owner_id", columnList = "owner_id"),
                @Index(name = "idx_classrooms_status", columnList = "status"),
                @Index(name = "idx_classrooms_subject_grade", columnList = "subject, grade")
        }
)
public class Classroom extends BaseUuidEntity {

    @Column(name = "numeric_id", nullable = false, unique = true, updatable = false)
    private Long numericId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "code", length = 60)
    private String code;

    @Column(name = "subject", length = 100)
    private String subject;

    @Column(name = "grade", length = 50)
    private String grade;

    @Column(name = "school_year", length = 50)
    private String schoolYear;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "cover_file_id")
    private UUID coverFileId;

    @Column(name = "join_code", length = 16)
    private String joinCode;

    @Builder.Default
    @Column(name = "join_code_enabled", nullable = false)
    private boolean joinCodeEnabled = true;

    @Builder.Default
    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired = true;

    @Column(name = "max_students")
    private Integer maxStudents;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ClassroomStatus status = ClassroomStatus.ACTIVE;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
