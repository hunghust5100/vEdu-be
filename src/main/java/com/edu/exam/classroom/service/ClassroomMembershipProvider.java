package com.edu.exam.classroom.service;

import java.util.List;
import java.util.UUID;

/**
 * Hợp đồng đọc chéo trạng thái lớp học & thành viên cho các module khác ({@code course}, {@code examsession}).
 */
public interface ClassroomMembershipProvider {

    boolean isClassroomActive(UUID classroomId);

    boolean isActiveMember(UUID classroomId, UUID userId);

    boolean isTeacherOrOwner(UUID classroomId, UUID userId);

    boolean isOwner(UUID classroomId, UUID userId);

    List<UUID> findActiveClassroomIdsByUser(UUID userId);

    List<UUID> findActiveStudentIds(UUID classroomId);
}
