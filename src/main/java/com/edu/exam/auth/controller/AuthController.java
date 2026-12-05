package com.edu.exam.auth.controller;

import com.edu.exam.auth.dto.AuthResponse;
import com.edu.exam.auth.dto.LoginRequest;
import com.edu.exam.auth.dto.LogoutRequest;
import com.edu.exam.auth.dto.RefreshTokenRequest;
import com.edu.exam.auth.dto.RegisterRequest;
import com.edu.exam.auth.service.AuthService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.dto.ChangePasswordRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller xử lý đăng ký, đăng nhập, làm mới token, đăng xuất và thao tác hồ sơ cá nhân (/auth/me).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Xác thực JWT và quản lý tài khoản cá nhân")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Đăng ký tài khoản mới (mặc định vai trò STUDENT)")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request
    ) {
        AuthResponse response = authService.register(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Registered successfully"));
    }

    @PostMapping("/login")
    @Operation(summary = "Đăng nhập bằng tên đăng nhập hoặc email")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.login(request), "Logged in successfully"));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Làm mới Access Token và xoay vòng Refresh Token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.refresh(request), "Token refreshed successfully"));
    }

    @PostMapping("/logout")
    @Operation(summary = "Đăng xuất và thu hồi token")
    public ResponseEntity<ApiResponse<Void>> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = AppConstants.AUTHORIZATION_HEADER, required = false) String authHeader,
            @RequestBody(required = false) LogoutRequest request
    ) {
        authService.logout(principal.getId(), authHeader, request);
        return ResponseEntity.ok(ApiResponse.okMessage("Logged out successfully"));
    }

    @GetMapping("/me")
    @Operation(summary = "Lấy thông tin hồ sơ của tài khoản đang đăng nhập")
    public ResponseEntity<ApiResponse<UserResponse>> getMe(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getMe(principal.getId())));
    }

    @PutMapping("/me")
    @Operation(summary = "Tự cập nhật hồ sơ cá nhân của tài khoản đang đăng nhập")
    public ResponseEntity<ApiResponse<UserResponse>> updateMe(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        UserResponse response = authService.updateMe(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Profile updated successfully"));
    }

    @PatchMapping("/me/password")
    @Operation(summary = "Tự đổi mật khẩu của tài khoản đang đăng nhập")
    public ResponseEntity<ApiResponse<Void>> changeMyPassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changeMyPassword(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password changed successfully"));
    }
}
