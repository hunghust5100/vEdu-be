package com.edu.exam.auth.service;

import com.edu.exam.auth.dto.AuthResponse;
import com.edu.exam.auth.dto.LoginRequest;
import com.edu.exam.auth.dto.LogoutRequest;
import com.edu.exam.auth.dto.RefreshTokenRequest;
import com.edu.exam.auth.dto.RegisterRequest;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.dto.ChangePasswordRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UserResponse;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * Giao diện định nghĩa các nghiệp vụ xác thực, cấp phát/thu hồi JWT và thao tác hồ sơ cá nhân.
 */
public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(RefreshTokenRequest request);

    void logout(UUID currentUserId, String authorizationHeader, LogoutRequest request);

    UserResponse getMe(UUID currentUserId);

    UserResponse updateMe(UUID currentUserId, UpdateProfileRequest request);

    UserResponse updateMyAvatar(UserPrincipal principal, MultipartFile file);

    UserResponse deleteMyAvatar(UserPrincipal principal);

    void changeMyPassword(UUID currentUserId, ChangePasswordRequest request);
}
