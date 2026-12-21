package com.edu.exam.auth.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.JwtProperties;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.LoginAttemptService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.mapper.UserMapper;
import com.edu.exam.user.repository.UserRepository;
import com.edu.exam.user.service.UserService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplAvatarTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserService userService;
    @Mock
    private UserMapper userMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private JwtProperties jwtProperties;
    @Mock
    private TokenStoreService tokenStoreService;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private FileStorageService fileStorageService;

    private AuthServiceImpl authService;
    private UserPrincipal student;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository,
                userService,
                userMapper,
                passwordEncoder,
                jwtService,
                jwtProperties,
                tokenStoreService,
                loginAttemptService,
                fileStorageService
        );
        User user = User.builder()
                .username("student1")
                .email("student1@example.com")
                .passwordHash("hash")
                .fullName("Student One")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        student = UserPrincipal.from(user);
    }

    @Test
    void updateMyAvatar_uploadsSavesPermanentUrlAndDeletesPreviousManagedFile() {
        UUID oldFileId = UUID.randomUUID();
        UUID newFileId = UUID.randomUUID();
        String expectedUrl = "/api/v1/files/public/" + newFileId;
        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", new byte[]{1, 2, 3});

        when(userService.getUserById(student.getId()))
                .thenReturn(userResponse("/api/v1/files/public/" + oldFileId));
        when(fileStorageService.uploadFile(file, FileCategory.USER_AVATAR, FileVisibility.PUBLIC, student))
                .thenReturn(fileResponse(newFileId));
        when(userService.updateAvatarUrl(student.getId(), expectedUrl))
                .thenReturn(userResponse(expectedUrl));

        UserResponse result = authService.updateMyAvatar(student, file);

        assertThat(result.avatarUrl()).isEqualTo(expectedUrl);
        verify(fileStorageService).deleteFile(oldFileId, student);
    }

    @Test
    void updateMyAvatar_compensatesNewUploadWhenDbUpdateFails() {
        UUID newFileId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", new byte[]{1, 2, 3});

        when(userService.getUserById(student.getId())).thenReturn(userResponse("https://cdn.example.com/old.png"));
        when(fileStorageService.uploadFile(file, FileCategory.USER_AVATAR, FileVisibility.PUBLIC, student))
                .thenReturn(fileResponse(newFileId));
        when(userService.updateAvatarUrl(eq(student.getId()), any()))
                .thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> authService.updateMyAvatar(student, file))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("DB error");

        verify(fileStorageService).deleteFile(newFileId, student);
    }

    @Test
    void deleteMyAvatar_clearsUrlAndDeletesManagedFile() {
        UUID oldFileId = UUID.randomUUID();
        when(userService.getUserById(student.getId()))
                .thenReturn(userResponse("/api/v1/files/public/" + oldFileId));
        when(userService.updateAvatarUrl(student.getId(), null))
                .thenReturn(userResponse(null));

        UserResponse result = authService.deleteMyAvatar(student);

        assertThat(result.avatarUrl()).isNull();
        verify(fileStorageService).deleteFile(oldFileId, student);
    }

    @Test
    void deleteMyAvatar_skipsFileDeletionForExternalUrl() {
        when(userService.getUserById(student.getId()))
                .thenReturn(userResponse("https://cdn.example.com/external.png"));
        when(userService.updateAvatarUrl(student.getId(), null))
                .thenReturn(userResponse(null));

        authService.deleteMyAvatar(student);

        verify(fileStorageService, never()).deleteFile(any(), any());
    }

    private UserResponse userResponse(String avatarUrl) {
        return new UserResponse(
                student.getId(),
                student.getUsername(),
                student.getEmail(),
                "Student One",
                null,
                avatarUrl,
                null,
                UserRole.STUDENT,
                UserStatus.ACTIVE,
                false,
                Instant.now(),
                Instant.now(),
                Instant.now(),
                null,
                null
        );
    }

    private FileResponse fileResponse(UUID fileId) {
        return new FileResponse(
                fileId,
                "me.png",
                "image/png",
                3L,
                "0".repeat(64),
                "etag",
                FileCategory.USER_AVATAR,
                FileVisibility.PUBLIC,
                FileStatus.ACTIVE,
                student.getId(),
                Instant.now(),
                Instant.now()
        );
    }
}
