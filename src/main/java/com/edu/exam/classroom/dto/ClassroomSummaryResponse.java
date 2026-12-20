package com.edu.exam.classroom.dto;

import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomStatus;
import java.time.Instant;
import java.util.UUID;

public record ClassroomSummaryResponse(
        UUID id,
        Long numericId,
        String name,
        String code,
        String subject,
        String grade,
        String schoolYear,
        UUID coverFileId,
        String coverResolvedUrl,
        boolean joinCodeEnabled,
        boolean approvalRequired,
        Integer maxStudents,
        ClassroomStatus status,
        UUID ownerId,
        ClassroomMemberRole myRole,
        long studentCount,
        long teacherCount,
        long pendingCount,
        Instant createdAt,
        Instant updatedAt
) {
}
