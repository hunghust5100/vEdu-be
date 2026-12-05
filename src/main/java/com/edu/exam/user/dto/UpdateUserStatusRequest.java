package com.edu.exam.user.dto;

import com.edu.exam.user.entity.UserStatus;
import jakarta.validation.constraints.NotNull;

/**
 * DTO yêu cầu thay đổi trạng thái hoạt động của người dùng.
 */
public record UpdateUserStatusRequest(
        @NotNull(message = "Status is required")
        UserStatus status
) {
}
