package com.edu.exam.classroom.dto;

import com.edu.exam.classroom.entity.ClassroomMemberRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Thêm thành viên trực tiếp vào lớp học: hỗ trợ chỉ định {@code userId} HOẶC {@code identifier} (email/username).
 */
public record AddClassroomMemberRequest(
        UUID userId,
        @Size(max = 255, message = "identifier must not exceed 255 characters")
        String identifier,
        @NotNull(message = "memberRole is required")
        ClassroomMemberRole memberRole
) {
}
