package com.edu.exam.user.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.JwtProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.token.LoginAttemptService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.dto.UpdateUserStatusRequest;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.mapper.UserMapper;
import com.edu.exam.user.repository.UserRepository;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenStoreService tokenStoreService;
    @Mock
    private LoginAttemptService loginAttemptService;

    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setAccessTokenExpirationSeconds(900);
        userService = new UserServiceImpl(
                userRepository,
                new UserMapper(),
                passwordEncoder,
                tokenStoreService,
                loginAttemptService,
                jwtProperties
        );
    }

    @Test
    void deleteUser_softDeletesAndRevokesSessions() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .username("alice")
                .email("alice@exam.local")
                .passwordHash("hash")
                .fullName("Alice")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(userId);

        when(userRepository.findByIdAndStatusNot(userId, UserStatus.DELETED)).thenReturn(Optional.of(user));

        userService.deleteUser(userId);

        assertThat(user.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(user.getDeletedAt()).isNotNull();
        verify(userRepository, never()).delete(any(User.class));
        verify(userRepository).save(user);
        verify(tokenStoreService).revokeAllRefreshTokens(userId);
        verify(tokenStoreService).markTokensInvalidBefore(eq(userId), any(), eq(Duration.ofSeconds(900)));
        verify(loginAttemptService).unlock(userId);
    }

    @Test
    void updateUserStatus_rejectsDeletedStatus() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> userService.updateUserStatus(userId, new UpdateUserStatusRequest(UserStatus.DELETED)))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_REQUEST);
    }
}
