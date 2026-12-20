package com.edu.exam.attempt.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.attempt.dto.AttemptPaperResponse;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.service.AttemptService;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.security.CustomAccessDeniedHandler;
import com.edu.exam.security.CustomAuthenticationEntryPoint;
import com.edu.exam.security.CustomUserDetailsService;
import com.edu.exam.security.JwtAuthenticationFilter;
import com.edu.exam.security.SecurityConfig;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AttemptController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class AttemptControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AttemptService attemptService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void startPracticeAttempt_requiresAuthAndAllowsStudent() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UUID examId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();

        when(attemptService.startPracticeAttempt(any(), any(), any())).thenReturn(new AttemptPaperResponse(
                attemptId, 1L, AttemptMode.PRACTICE, examId, null, "Đề luyện 1", "Toán", "12",
                1, AttemptStatus.IN_PROGRESS, Instant.now(), null, BigDecimal.TEN, 10,
                null, null, null, List.of(), List.of()
        ));

        mockMvc.perform(post("/api/v1/practice/exams/" + examId + "/attempts"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/practice/exams/" + examId + "/attempts").with(user(student)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.mode").value("PRACTICE"));
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase()).email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash").fullName("Test " + role.name()).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
