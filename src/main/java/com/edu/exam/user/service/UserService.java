package com.edu.exam.user.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.user.dto.AdminResetPasswordRequest;
import com.edu.exam.user.dto.ChangePasswordRequest;
import com.edu.exam.user.dto.CreateUserRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UpdateUserRequest;
import com.edu.exam.user.dto.UpdateUserStatusRequest;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Giao diện định nghĩa các nghiệp vụ quản lý người dùng.
 */
public interface UserService {

    UserResponse createUser(CreateUserRequest request);

    UserResponse getUserById(UUID id);

    UserResponse getUserByEmail(String email);

    UserResponse getUserByUsername(String username);

    PageResponse<UserResponse> searchUsers(
            String keyword,
            UserRole role,
            UserStatus status,
            Boolean emailVerified,
            Pageable pageable
    );

    UserResponse updateUser(UUID id, UpdateUserRequest request);

    UserResponse updateProfile(UUID id, UpdateProfileRequest request);

    UserResponse updateAvatarUrl(UUID id, String avatarUrl);

    UserResponse updateUserStatus(UUID id, UpdateUserStatusRequest request);

    void changePassword(UUID id, ChangePasswordRequest request);

    void resetPasswordByAdmin(UUID id, AdminResetPasswordRequest request);

    UserResponse unlockUser(UUID id);

    void deleteUser(UUID id);
}
