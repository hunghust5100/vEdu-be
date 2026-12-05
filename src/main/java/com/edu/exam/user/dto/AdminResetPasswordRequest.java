package com.edu.exam.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO dùng cho quản trị viên đặt lại mật khẩu cho tài khoản người dùng.
 */
public record AdminResetPasswordRequest(
        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 100, message = "New password must be between 8 and 100 characters")
        String newPassword
) {
}
