package com.edu.exam.auth.service.impl;

import com.edu.exam.auth.dto.AuthResponse;
import com.edu.exam.auth.dto.LoginRequest;
import com.edu.exam.auth.dto.LogoutRequest;
import com.edu.exam.auth.dto.RefreshTokenRequest;
import com.edu.exam.auth.dto.RegisterRequest;
import com.edu.exam.auth.service.AuthService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.config.JwtProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.token.JwtClaims;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.JwtService.GeneratedToken;
import com.edu.exam.security.token.LoginAttemptService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.dto.ChangePasswordRequest;
import com.edu.exam.user.dto.CreateUserRequest;
import com.edu.exam.user.dto.UpdateProfileRequest;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.mapper.UserMapper;
import com.edu.exam.user.repository.UserRepository;
import com.edu.exam.user.service.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ xác thực người dùng, phát hành JWT HS256, xoay vòng và thu hồi token trên Redis.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final UserService userService;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final TokenStoreService tokenStoreService;
    private final LoginAttemptService loginAttemptService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        CreateUserRequest createRequest = new CreateUserRequest(
                request.username(),
                request.email(),
                request.password(),
                request.fullName(),
                request.phoneNumber(),
                request.avatarUrl(),
                request.dateOfBirth(),
                UserRole.STUDENT
        );
        UserResponse created = userService.createUser(createRequest);
        User user = userRepository.findById(created.id())
                .orElseThrow(() -> new AppException(ErrorCode.INTERNAL_ERROR));
        user.setLastLoginAt(Instant.now());
        User savedUser = userRepository.save(user);
        return issueTokensAndBuildResponse(savedUser);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();
        User user = userRepository.findByUsernameIgnoreCaseAndStatusNot(identifier, UserStatus.DELETED)
                .or(() -> userRepository.findByEmailIgnoreCaseAndStatusNot(identifier, UserStatus.DELETED))
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_INVALID_CREDENTIALS));

        ensureUserActive(user);
        loginAttemptService.checkNotTemporarilyLocked(user.getId());

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptService.recordFailedLogin(user.getId());
            throw new AppException(ErrorCode.AUTH_INVALID_CREDENTIALS);
        }

        loginAttemptService.resetFailures(user.getId());
        user.setLastLoginAt(Instant.now());
        User savedUser = userRepository.save(user);
        return issueTokensAndBuildResponse(savedUser);
    }

    @Override
    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        JwtClaims claims = jwtService.parseAndVerify(
                request.refreshToken().trim(),
                JwtService.TOKEN_TYPE_REFRESH
        );
        if (!tokenStoreService.consumeRefreshToken(claims.userId(), claims.jti())) {
            throw new AppException(ErrorCode.AUTH_INVALID_TOKEN, "Refresh token is invalid or revoked");
        }

        User user = userRepository.findByIdAndStatusNot(claims.userId(), UserStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_INVALID_TOKEN));
        ensureUserActive(user);

        return issueTokensAndBuildResponse(user);
    }

    @Override
    public void logout(UUID currentUserId, String authorizationHeader, LogoutRequest request) {
        if (authorizationHeader != null && authorizationHeader.startsWith(AppConstants.BEARER_PREFIX)) {
            String accessToken = authorizationHeader.substring(AppConstants.BEARER_PREFIX.length()).trim();
            try {
                JwtClaims accessClaims = jwtService.parseAndVerify(
                        accessToken,
                        JwtService.TOKEN_TYPE_ACCESS
                );
                if (currentUserId.equals(accessClaims.userId())) {
                    Duration remainingTtl = Duration.between(Instant.now(), accessClaims.expiresAt());
                    tokenStoreService.blacklistAccessToken(accessClaims.jti(), remainingTtl);
                }
            } catch (AppException ignored) {
            }
        }

        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            try {
                JwtClaims refreshClaims = jwtService.parseAndVerify(
                        request.refreshToken().trim(),
                        JwtService.TOKEN_TYPE_REFRESH
                );
                if (currentUserId.equals(refreshClaims.userId())) {
                    tokenStoreService.revokeRefreshToken(refreshClaims.userId(), refreshClaims.jti());
                }
            } catch (AppException ignored) {
            }
        }
    }

    @Override
    public UserResponse getMe(UUID currentUserId) {
        return userService.getUserById(currentUserId);
    }

    @Override
    @Transactional
    public UserResponse updateMe(UUID currentUserId, UpdateProfileRequest request) {
        return userService.updateProfile(currentUserId, request);
    }

    @Override
    @Transactional
    public void changeMyPassword(UUID currentUserId, ChangePasswordRequest request) {
        userService.changePassword(currentUserId, request);
    }

    private void ensureUserActive(User user) {
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED);
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AppException(ErrorCode.AUTH_ACCOUNT_DISABLED);
        }
    }

    private AuthResponse issueTokensAndBuildResponse(User user) {
        GeneratedToken accessToken = jwtService.generateAccessToken(user);
        GeneratedToken refreshToken = jwtService.generateRefreshToken(user);
        tokenStoreService.storeRefreshToken(
                user.getId(),
                refreshToken.claims().jti(),
                Duration.ofSeconds(jwtProperties.getRefreshTokenExpirationSeconds())
        );

        return new AuthResponse(
                accessToken.token(),
                refreshToken.token(),
                "Bearer",
                jwtProperties.getAccessTokenExpirationSeconds(),
                userMapper.toResponse(user)
        );
    }
}
