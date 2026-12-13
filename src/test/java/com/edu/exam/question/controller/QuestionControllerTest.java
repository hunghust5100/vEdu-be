package com.edu.exam.question.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.question.service.QuestionService;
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

@WebMvcTest(controllers = QuestionController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class QuestionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuestionService questionService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void createQuestion_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);

        String body = """
                {
                  "type": "TRUE_FALSE",
                  "content": [{"type": "text", "text": "2 là số nguyên tố."}],
                  "answer": {"type": "TRUE_FALSE", "value": true}
                }
                """;

        mockMvc.perform(post("/api/v1/questions")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        UUID id = UUID.randomUUID();
        when(questionService.createQuestion(any(), any())).thenReturn(new QuestionResponse(
                id,
                1L,
                QuestionType.TRUE_FALSE,
                List.of(new TextBlock("2 là số nguyên tố.")),
                new QuestionPayload.TrueFalsePayload("Đúng", "Sai"),
                new QuestionAnswer.TrueFalseAnswer(true),
                null,
                BigDecimal.ONE,
                "Toán",
                "12",
                QuestionDifficulty.RECOGNITION,
                1,
                "Mức độ 1 - Nhận biết",
                null,
                List.of(),
                QuestionStatus.ACTIVE,
                ContentVisibility.PRIVATE,
                teacher.getId(),
                null,
                null,
                0L,
                Instant.now(),
                Instant.now()
        ));

        mockMvc.perform(post("/api/v1/questions")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.numericId").value(1));
    }

    @Test
    void getQuestionByNumericId_returnsQuestionForTeacher() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID id = UUID.randomUUID();
        when(questionService.getQuestionByNumericId(eq(42L), eq(true), any())).thenReturn(new QuestionResponse(
                id,
                42L,
                QuestionType.SHORT_ANSWER,
                List.of(new TextBlock("1+1=?")),
                new QuestionPayload.ShortAnswerPayload(false, true, null, null),
                new QuestionAnswer.ShortAnswerAnswer("2", List.of(), null),
                null,
                BigDecimal.ONE,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                QuestionStatus.ACTIVE,
                ContentVisibility.PRIVATE,
                teacher.getId(),
                null,
                null,
                0L,
                Instant.now(),
                Instant.now()
        ));

        mockMvc.perform(get("/api/v1/questions/by-number/42").with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.numericId").value(42));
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
