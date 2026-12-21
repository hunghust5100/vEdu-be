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
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.token.JwtClaims;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.JwtService.GeneratedToken;
import com.edu.exam.security.token.LoginAttemptService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Triển khai nghiệp vụ xác thực người dùng, phát hành JWT HS256, xoay vòng và thu hồi token trên Redis.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    private static final Pattern MANAGED_PUBLIC_FILE_PATTERN = Pattern.compile(
            "^/api/v1/files/public/([0-9a-fA-F\\-]{36})$"
    );

    private final UserRepository userRepository;
    private final UserService userService;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final TokenStoreService tokenStoreService;
    private final LoginAttemptService loginAttemptService;
    private final FileStorageService fileStorageService;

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
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UserResponse updateMyAvatar(UserPrincipal principal, MultipartFile file) {
        String previousAvatarUrl = userService.getUserById(principal.getId()).avatarUrl();
        FileResponse uploaded = fileStorageService.uploadFile(
                file,
                FileCategory.USER_AVATAR,
                FileVisibility.PUBLIC,
                principal
        );

        String newAvatarUrl = AppConstants.API_V1_PREFIX + "/files/public/" + uploaded.id();
        UserResponse updated;
        try {
            updated = userService.updateAvatarUrl(principal.getId(), newAvatarUrl);
        } catch (RuntimeException ex) {
            deleteManagedFileQuietly(uploaded.id(), principal);
            throw ex;
        }

        UUID previousFileId = extractManagedPublicFileId(previousAvatarUrl);
        if (previousFileId != null && !previousFileId.equals(uploaded.id())) {
            deleteManagedFileQuietly(previousFileId, principal);
        }
        return updated;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UserResponse deleteMyAvatar(UserPrincipal principal) {
        String previousAvatarUrl = userService.getUserById(principal.getId()).avatarUrl();
        UserResponse updated = userService.updateAvatarUrl(principal.getId(), null);

        UUID previousFileId = extractManagedPublicFileId(previousAvatarUrl);
        if (previousFileId != null) {
            deleteManagedFileQuietly(previousFileId, principal);
        }
        return updated;
    }

    private UUID extractManagedPublicFileId(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        Matcher matcher = MANAGED_PUBLIC_FILE_PATTERN.matcher(url.trim());
        if (!matcher.matches()) {
            return null;
        }
        try {
            return UUID.fromString(matcher.group(1));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void deleteManagedFileQuietly(UUID fileId, UserPrincipal principal) {
        try {
            fileStorageService.deleteFile(fileId, principal);
        } catch (RuntimeException ex) {
            log.warn("Failed to delete avatar file '{}' for user '{}': {}", fileId, principal.getId(), ex.getMessage());
        }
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
