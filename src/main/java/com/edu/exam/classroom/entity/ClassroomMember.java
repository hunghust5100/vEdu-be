package com.edu.exam.classroom.entity;

import com.edu.exam.common.base.BaseUuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Thực thể Thành viên lớp học (liên kết logic No-FK giữa {@code classrooms} và {@code users}).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "classroom_members",
        indexes = {
                @Index(name = "idx_classroom_members_user_status", columnList = "user_id, status"),
                @Index(name = "idx_classroom_members_classroom_role_status", columnList = "classroom_id, member_role, status")
        }
)
public class ClassroomMember extends BaseUuidEntity {

    @Column(name = "classroom_id", nullable = false)
    private UUID classroomId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "member_role", nullable = false, length = 20)
    private ClassroomMemberRole memberRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ClassroomMemberStatus status;

    @Column(name = "joined_at")
    private Instant joinedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "removed_at")
    private Instant removedAt;
}
