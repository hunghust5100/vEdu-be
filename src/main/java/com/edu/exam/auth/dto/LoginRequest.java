package com.edu.exam.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * DTO yêu cầu đăng nhập bằng tên đăng nhập hoặc email cùng mật khẩu.
 */
public record LoginRequest(
        @NotBlank(message = "Username or email is required")
        String identifier,

        @NotBlank(message = "Password is required")
        String password
) {
}
