package com.edu.exam.user.dto;

import com.edu.exam.user.entity.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * DTO yêu cầu cập nhật thông tin hồ sơ và vai trò của người dùng.
 */
public record UpdateUserRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String fullName,

        @Size(max = 20, message = "Phone number must not exceed 20 characters")
        @Pattern(
                regexp = "^(\\+?[0-9]{9,15})?$",
                message = "Phone number format is invalid"
        )
        String phoneNumber,

        @Size(max = 500, message = "Avatar URL must not exceed 500 characters")
        String avatarUrl,

        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        UserRole role
) {
}
