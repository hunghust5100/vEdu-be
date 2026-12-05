package com.edu.exam.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * DTO yêu cầu làm mới cặp Access Token và Refresh Token.
 */
public record RefreshTokenRequest(
        @NotBlank(message = "Refresh token is required")
        String refreshToken
) {
}
