package com.edu.exam.auth.dto;

/**
 * DTO tùy chọn gửi kèm Refresh Token cần thu hồi khi đăng xuất.
 */
public record LogoutRequest(
        String refreshToken
) {
}
