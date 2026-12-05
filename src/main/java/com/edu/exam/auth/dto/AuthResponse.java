package com.edu.exam.auth.dto;

import com.edu.exam.user.dto.UserResponse;

/**
 * DTO phản hồi sau khi đăng ký, đăng nhập hoặc làm mới token thành công.
 */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        UserResponse user
) {
}
