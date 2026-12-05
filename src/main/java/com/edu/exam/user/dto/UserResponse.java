package com.edu.exam.user.dto;

import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * DTO phản hồi thông tin người dùng (không bao gồm mật khẩu đã băm).
 */
public record UserResponse(
        UUID id,
        String username,
        String email,
        String fullName,
        String phoneNumber,
        String avatarUrl,
        LocalDate dateOfBirth,
        UserRole role,
        UserStatus status,
        boolean emailVerified,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        UUID createdBy,
        UUID updatedBy
) {
}
