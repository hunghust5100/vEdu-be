package com.edu.exam.user.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.config.JwtProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.exception.ResourceNotFoundException;
import com.edu.exam.security.token.LoginAttemptService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.dto.AdminResetPasswordRequest;
import com.edu.exam.user.dto.ChangePasswordRequest;
import com.edu.exam.user.dto.CreateUserRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UpdateUserRequest;
import com.edu.exam.user.dto.UpdateUserStatusRequest;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.mapper.UserMapper;
import com.edu.exam.user.repository.UserRepository;
import com.edu.exam.user.repository.UserSpecification;
import com.edu.exam.user.service.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ quản lý người dùng (kiểm tra trùng lặp, mã hóa mật khẩu, tìm kiếm phân trang).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenStoreService tokenStoreService;
    private final LoginAttemptService loginAttemptService;
    private final JwtProperties jwtProperties;

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String username = request.username().trim();
        String email = UserMapper.normalizeEmail(request.email());
        String phoneNumber = UserMapper.trimToNull(request.phoneNumber());

        if (userRepository.existsByUsernameIgnoreCaseAndStatusNot(username, UserStatus.DELETED)) {
            throw new AppException(ErrorCode.USER_USERNAME_ALREADY_EXISTS);
        }
        if (userRepository.existsByEmailIgnoreCaseAndStatusNot(email, UserStatus.DELETED)) {
            throw new AppException(ErrorCode.USER_EMAIL_ALREADY_EXISTS);
        }
        if (phoneNumber != null && userRepository.existsByPhoneNumberAndStatusNot(phoneNumber, UserStatus.DELETED)) {
            throw new AppException(ErrorCode.USER_PHONE_ALREADY_EXISTS);
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        User user = userMapper.toEntity(request, encodedPassword);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    public UserResponse getUserById(UUID id) {
        return userMapper.toResponse(findUserOrThrow(id));
    }

    @Override
    public UserResponse getUserByEmail(String email) {
        String normalizedEmail = UserMapper.normalizeEmail(email);
        User user = userRepository.findByEmailIgnoreCaseAndStatusNot(normalizedEmail, UserStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", normalizedEmail));
        return userMapper.toResponse(user);
    }

    @Override
    public UserResponse getUserByUsername(String username) {
        String normalizedUsername = username.trim();
        User user = userRepository.findByUsernameIgnoreCaseAndStatusNot(normalizedUsername, UserStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", normalizedUsername));
        return userMapper.toResponse(user);
    }

    @Override
    public PageResponse<UserResponse> searchUsers(
            String keyword,
            UserRole role,
            UserStatus status,
            Boolean emailVerified,
            Pageable pageable
    ) {
        Page<User> page = userRepository.findAll(
                UserSpecification.withFilters(keyword, role, status, emailVerified),
                pageable
        );
        return PageResponse.from(page, userMapper::toResponse);
    }

    @Override
    @Transactional
    public UserResponse updateUser(UUID id, UpdateUserRequest request) {
        User user = findUserOrThrow(id);
        validatePhoneAvailableForUpdate(request.phoneNumber(), id);

        userMapper.updateEntity(user, request);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UUID id, UpdateProfileRequest request) {
        User user = findUserOrThrow(id);
        validatePhoneAvailableForUpdate(request.phoneNumber(), id);

        userMapper.updateProfile(user, request);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateAvatarUrl(UUID id, String avatarUrl) {
        User user = findUserOrThrow(id);
        user.setAvatarUrl(UserMapper.trimToNull(avatarUrl));
        return userMapper.toResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(UUID id, UpdateUserStatusRequest request) {
        if (request.status() == UserStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete a user");
        }
        User user = findUserOrThrow(id);
        user.setStatus(request.status());
        User saved = userRepository.save(user);
        if (request.status() != UserStatus.ACTIVE) {
            revokeAllSessions(id);
        }
        return userMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void changePassword(UUID id, ChangePasswordRequest request) {
        User user = findUserOrThrow(id);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.USER_INVALID_CURRENT_PASSWORD);
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new AppException(ErrorCode.USER_NEW_PASSWORD_SAME_AS_CURRENT);
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        revokeAllSessions(id);
    }

    @Override
    @Transactional
    public void resetPasswordByAdmin(UUID id, AdminResetPasswordRequest request) {
        User user = findUserOrThrow(id);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        revokeAllSessions(id);
    }

    @Override
    @Transactional
    public UserResponse unlockUser(UUID id) {
        User user = findUserOrThrow(id);
        loginAttemptService.unlock(id);
        if (user.getStatus() == UserStatus.LOCKED) {
            user.setStatus(UserStatus.ACTIVE);
            user = userRepository.save(user);
        }
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public void deleteUser(UUID id) {
        User user = findUserOrThrow(id);
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(Instant.now());
        userRepository.save(user);
        revokeAllSessions(id);
        loginAttemptService.unlock(id);
    }

    private void revokeAllSessions(UUID userId) {
        tokenStoreService.revokeAllRefreshTokens(userId);
        tokenStoreService.markTokensInvalidBefore(
                userId,
                Instant.now(),
                Duration.ofSeconds(jwtProperties.getAccessTokenExpirationSeconds())
        );
    }

    private void validatePhoneAvailableForUpdate(String rawPhoneNumber, UUID id) {
        String phoneNumber = UserMapper.trimToNull(rawPhoneNumber);
        if (phoneNumber != null && userRepository.existsByPhoneNumberAndIdNotAndStatusNot(phoneNumber, id, UserStatus.DELETED)) {
            throw new AppException(ErrorCode.USER_PHONE_ALREADY_EXISTS);
        }
    }

    private User findUserOrThrow(UUID id) {
        return userRepository.findByIdAndStatusNot(id, UserStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
    }
}
