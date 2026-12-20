package com.edu.exam.grading.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.grading.service.GradingService;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = GradingController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class GradingControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private GradingService gradingService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void gradingQueue_deniesStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);

        when(gradingService.listGradingQueue(any(), any(), any(), any(), any()))
                .thenReturn(PageResponse.from(Page.empty()));

        mockMvc.perform(get("/api/v1/grading/queue"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/grading/queue").with(user(student)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/grading/queue").with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void publishGrades_allowsTeacher() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID sessionId = UUID.randomUUID();

        when(gradingService.publishSessionGrades(any(), any())).thenReturn(Map.of("publishedCount", 3));

        mockMvc.perform(post("/api/v1/grading/sessions/" + sessionId + "/publish").with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedCount").value(3));
    }

    private UserPrincipal createPrincipal(UserRole role) {
        User user = User.builder()
                .username(role.name().toLowerCase()).email(role.name().toLowerCase() + "@exam.local")
                .passwordHash("hash").fullName("Test " + role.name()).role(role).status(UserStatus.ACTIVE).build();
        user.setId(UUID.randomUUID());
        return UserPrincipal.from(user);
    }
}
