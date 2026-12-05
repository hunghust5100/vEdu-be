package com.edu.exam.user.mapper;

import com.edu.exam.user.dto.CreateUserRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UpdateUserRequest;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Chuyển đổi dữ liệu giữa thực thể {@link User} và các DTO của module user.
 */
@Component
public class UserMapper {

    public User toEntity(CreateUserRequest request, String encodedPassword) {
        return User.builder()
                .username(request.username().trim())
                .email(normalizeEmail(request.email()))
                .passwordHash(encodedPassword)
                .fullName(request.fullName().trim())
                .phoneNumber(trimToNull(request.phoneNumber()))
                .avatarUrl(trimToNull(request.avatarUrl()))
                .dateOfBirth(request.dateOfBirth())
                .role(request.role() != null ? request.role() : UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .build();
    }

    public void updateEntity(User user, UpdateUserRequest request) {
        applyProfileFields(
                user,
                request.fullName(),
                request.phoneNumber(),
                request.avatarUrl(),
                request.dateOfBirth()
        );
        if (request.role() != null) {
            user.setRole(request.role());
        }
    }

    public void updateProfile(User user, UpdateProfileRequest request) {
        applyProfileFields(
                user,
                request.fullName(),
                request.phoneNumber(),
                request.avatarUrl(),
                request.dateOfBirth()
        );
    }

    private void applyProfileFields(
            User user,
            String fullName,
            String phoneNumber,
            String avatarUrl,
            LocalDate dateOfBirth
    ) {
        user.setFullName(fullName.trim());
        user.setPhoneNumber(trimToNull(phoneNumber));
        user.setAvatarUrl(trimToNull(avatarUrl));
        user.setDateOfBirth(dateOfBirth);
    }

    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getAvatarUrl(),
                user.getDateOfBirth(),
                user.getRole(),
                user.getStatus(),
                user.isEmailVerified(),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getCreatedBy(),
                user.getUpdatedBy()
        );
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
