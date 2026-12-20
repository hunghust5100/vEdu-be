package com.edu.exam.examsession.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.examsession.dto.ExamSessionEligibilityResponse;
import com.edu.exam.examsession.dto.ExamSessionResponse;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.service.ExamSessionService;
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
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ExamSessionController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class ExamSessionControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ExamSessionService examSessionService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void createSession_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID sessionId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        String body = """
                {
                  "examId": "%s",
                  "title": "Thi thử THPT",
                  "scopeType": "PUBLIC",
                  "durationMinutes": 60
                }
                """.formatted(examId);

        when(examSessionService.createSession(any(), any())).thenReturn(new ExamSessionResponse(
                sessionId, 1L, examId, "Thi thử THPT", null, ExamSessionScopeType.PUBLIC,
                null, null, null, null, null, 60, 30, 1, ScoreAggregationPolicy.HIGHEST,
                false, false, false, null, null, false, 0, null, ExamSessionStatus.DRAFT,
                teacher.getId(), 0L, Instant.now(), Instant.now()
        ));

        mockMvc.perform(post("/api/v1/exam-sessions")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/exam-sessions")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Thi thử THPT"));
    }

    @Test
    void checkEligibility_allowsStudent() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UUID sessionId = UUID.randomUUID();
        when(examSessionService.checkEligibility(any(), any())).thenReturn(new ExamSessionEligibilityResponse(
                sessionId, true, null, false, 0, 1, 1, 60, null, null, null
        ));

        mockMvc.perform(get("/api/v1/exam-sessions/" + sessionId + "/eligibility").with(user(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true));
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase()).email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash").fullName("Test " + role.name()).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
