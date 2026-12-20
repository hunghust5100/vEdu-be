package com.edu.exam.classroom.dto;

import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import java.time.Instant;
import java.util.UUID;

public record ClassroomMemberResponse(
        UUID id,
        UUID classroomId,
        UUID userId,
        String username,
        String fullName,
        String email,
        String avatarUrl,
        ClassroomMemberRole memberRole,
        ClassroomMemberStatus status,
        Instant joinedAt,
        UUID approvedBy,
        Instant removedAt,
        Instant createdAt
) {
}
