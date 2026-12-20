package com.edu.exam.classroom.repository;

import com.edu.exam.classroom.entity.ClassroomMember;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository truy vấn thành viên lớp học {@link ClassroomMember} kèm thống kê theo lô (không N+1).
 */
public interface ClassroomMemberRepository extends JpaRepository<ClassroomMember, UUID> {

    interface ClassroomMemberCountProjection {
        UUID getClassroomId();

        ClassroomMemberRole getMemberRole();

        ClassroomMemberStatus getStatus();

        long getTotal();
    }

    Optional<ClassroomMember> findByIdAndClassroomId(UUID id, UUID classroomId);

    Optional<ClassroomMember> findByClassroomIdAndUserIdAndStatusIn(
            UUID classroomId,
            UUID userId,
            Collection<ClassroomMemberStatus> statuses
    );

    Optional<ClassroomMember> findByClassroomIdAndUserIdAndStatus(
            UUID classroomId,
            UUID userId,
            ClassroomMemberStatus status
    );

    boolean existsByClassroomIdAndUserIdAndStatus(
            UUID classroomId,
            UUID userId,
            ClassroomMemberStatus status
    );

    boolean existsByClassroomIdAndUserIdAndStatusIn(
            UUID classroomId,
            UUID userId,
            Collection<ClassroomMemberStatus> statuses
    );

    long countByClassroomIdAndMemberRoleAndStatus(
            UUID classroomId,
            ClassroomMemberRole memberRole,
            ClassroomMemberStatus status
    );

    List<ClassroomMember> findByUserIdAndStatus(UUID userId, ClassroomMemberStatus status);

    List<ClassroomMember> findByClassroomIdInAndUserIdAndStatus(
            Collection<UUID> classroomIds,
            UUID userId,
            ClassroomMemberStatus status
    );

    @Query("""
            SELECT m.userId FROM ClassroomMember m
            WHERE m.classroomId = :classroomId
              AND m.memberRole = :role
              AND m.status = :status
            """)
    List<UUID> findUserIdsByClassroomIdAndMemberRoleAndStatus(
            @Param("classroomId") UUID classroomId,
            @Param("role") ClassroomMemberRole role,
            @Param("status") ClassroomMemberStatus status
    );

    @Query("""
            SELECT m.classroomId AS classroomId,
                   m.memberRole AS memberRole,
                   m.status AS status,
                   COUNT(m) AS total
            FROM ClassroomMember m
            WHERE m.classroomId IN :classroomIds
              AND m.status IN :statuses
            GROUP BY m.classroomId, m.memberRole, m.status
            """)
    List<ClassroomMemberCountProjection> countGroupedByClassroomIds(
            @Param("classroomIds") Collection<UUID> classroomIds,
            @Param("statuses") Collection<ClassroomMemberStatus> statuses
    );

    @Query("""
            SELECT m FROM ClassroomMember m
            WHERE m.classroomId = :classroomId
              AND (:role IS NULL OR m.memberRole = :role)
              AND (:status IS NULL OR m.status = :status)
              AND (:filterUserIds = false OR m.userId IN :userIds)
            """)
    Page<ClassroomMember> searchMembers(
            @Param("classroomId") UUID classroomId,
            @Param("role") ClassroomMemberRole role,
            @Param("status") ClassroomMemberStatus status,
            @Param("filterUserIds") boolean filterUserIds,
            @Param("userIds") Collection<UUID> userIds,
            Pageable pageable
    );
}
