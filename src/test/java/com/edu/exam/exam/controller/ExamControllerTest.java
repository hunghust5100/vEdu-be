package com.edu.exam.exam.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.dto.ExamDetailResponse;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.service.ExamService;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ExamController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class ExamControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExamService examService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void createExam_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);

        String body = """
                {
                  "title": "Đề kiểm tra Toán 12",
                  "subject": "Toán",
                  "grade": "12",
                  "durationMinutes": 90
                }
                """;

        mockMvc.perform(post("/api/v1/exams")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        UUID examId = UUID.randomUUID();
        when(examService.createExam(any(), any())).thenReturn(new ExamFullResponse(
                examId, 1L, "Đề kiểm tra Toán 12", "Toán", "12", null, null, null, null, "vi",
                90, BigDecimal.TEN, 0, null, null, null, null, null, false, false,
                ExamStatus.DRAFT, ContentVisibility.PRIVATE, teacher.getId(), 0L,
                List.of(), Instant.now(), Instant.now()
        ));

        mockMvc.perform(post("/api/v1/exams")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.numericId").value(1));
    }

    @Test
    void getExamByNumericId_returnsExamSummary() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID examId = UUID.randomUUID();
        when(examService.getExamByNumericId(eq(7L), eq(true), any())).thenReturn(new ExamDetailResponse(
                examId, 7L, "Đề số 7", "Toán", "12", null, "101", "2025-2026", null, "vi",
                90, BigDecimal.TEN, 10, null, null, null, null, null, true, true,
                ExamStatus.PUBLISHED, ContentVisibility.PUBLIC, teacher.getId(), 1L,
                List.of(), Instant.now(), Instant.now()
        ));

        mockMvc.perform(get("/api/v1/exams/by-number/7").with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.numericId").value(7));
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
