package com.edu.exam.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.auth.service.AuthService;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.security.CustomAccessDeniedHandler;
import com.edu.exam.security.CustomAuthenticationEntryPoint;
import com.edu.exam.security.CustomUserDetailsService;
import com.edu.exam.security.JwtAuthenticationFilter;
import com.edu.exam.security.SecurityConfig;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.dto.UserResponse;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class AuthControllerAvatarTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void updateMyAvatar_requiresAuthentication() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", new byte[]{1, 2, 3}
        );

        mockMvc.perform(multipart("/api/v1/auth/me/avatar").file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateMyAvatar_allowsStudentAndReturnsUpdatedUser() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        String avatarUrl = "/api/v1/files/public/" + UUID.randomUUID();
        when(authService.updateMyAvatar(any(), any())).thenReturn(toResponse(student, avatarUrl));

        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", new byte[]{1, 2, 3}
        );

        mockMvc.perform(multipart("/api/v1/auth/me/avatar")
                        .file(file)
                        .with(user(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.avatarUrl").value(avatarUrl));
    }

    @Test
    void deleteMyAvatar_clearsAvatarForAuthenticatedUser() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        when(authService.deleteMyAvatar(any())).thenReturn(toResponse(teacher, null));

        mockMvc.perform(delete("/api/v1/auth/me/avatar")
                        .with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.avatarUrl").doesNotExist());
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase())
                .email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash")
                .fullName("Test " + role.name())
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }

    private UserResponse toResponse(UserPrincipal principal, String avatarUrl) {
        return new UserResponse(
                principal.getId(),
                principal.getUsername(),
                principal.getEmail(),
                "Test User",
                null,
                avatarUrl,
                null,
                principal.getRole(),
                UserStatus.ACTIVE,
                false,
                Instant.now(),
                Instant.now(),
                Instant.now(),
                null,
                null
        );
    }
}
