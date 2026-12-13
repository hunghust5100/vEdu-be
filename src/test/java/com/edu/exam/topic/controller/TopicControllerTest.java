package com.edu.exam.topic.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.security.CustomAccessDeniedHandler;
import com.edu.exam.security.CustomAuthenticationEntryPoint;
import com.edu.exam.security.CustomUserDetailsService;
import com.edu.exam.security.JwtAuthenticationFilter;
import com.edu.exam.security.SecurityConfig;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.topic.dto.TopicResponse;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.TopicStatus;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TopicController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class TopicControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TopicService topicService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void createAndDeleteTopic_onlyAdminAllowedWhileReadAllowsAllRoles() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UserPrincipal admin = createPrincipal(UserRole.ADMIN);

        String body = """
                {
                  "educationLevel": "THPT",
                  "subject": "Toán",
                  "name": "Hàm số"
                }
                """;

        // Teacher & Student are strictly forbidden from creating/deleting topics
        mockMvc.perform(post("/api/v1/topics")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/topics")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        UUID topicId = UUID.randomUUID();
        when(topicService.createTopic(any(), any())).thenReturn(new TopicResponse(
                topicId, "THPT_TOAN_HAM_SO", EducationLevel.THPT, "THPT", "Toán", "Hàm số",
                null, 0, "THPT / Toán / Hàm số", null, 0, TopicStatus.ACTIVE, 0L,
                admin.getId(), 0L, Instant.now(), Instant.now()
        ));

        mockMvc.perform(post("/api/v1/topics")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullPath").value("THPT / Toán / Hàm số"));

        when(topicService.getTopicTree(any(), any(), eq(false))).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/topics/tree").with(user(student)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/topics/tree").with(user(teacher)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/topics/{id}", topicId).with(user(teacher)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/topics/{id}", topicId).with(user(admin)))
                .andExpect(status().isOk());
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
}
