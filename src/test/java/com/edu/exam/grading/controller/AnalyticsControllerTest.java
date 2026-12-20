package com.edu.exam.grading.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.grading.dto.ScoreboardResponse;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse;
import com.edu.exam.grading.service.LearningAnalyticsService;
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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AnalyticsController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class AnalyticsControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LearningAnalyticsService learningAnalyticsService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void mySummary_allowsStudent() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        when(learningAnalyticsService.getMySummary(any())).thenReturn(new StudentAnalyticsSummaryResponse(
                student.getId(), 2, new BigDecimal("75.00"), List.of(), List.of(), List.of()
        ));

        mockMvc.perform(get("/api/v1/analytics/my/summary").with(user(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCompletedAttempts").value(2));
    }

    @Test
    void scoreboard_deniesStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID sessionId = UUID.randomUUID();

        when(learningAnalyticsService.getScoreboard(any(), any())).thenReturn(new ScoreboardResponse(
                sessionId, "Kỳ 1", ScoreAggregationPolicy.HIGHEST, BigDecimal.TEN, 0, List.of()
        ));

        mockMvc.perform(get("/api/v1/exam-sessions/" + sessionId + "/scoreboard").with(user(student)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/exam-sessions/" + sessionId + "/scoreboard").with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionTitle").value("Kỳ 1"));
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase()).email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash").fullName("Test " + role.name()).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
