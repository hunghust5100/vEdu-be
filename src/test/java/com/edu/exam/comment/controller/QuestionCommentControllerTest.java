package com.edu.exam.comment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.comment.dto.CommentAuthorResponse;
import com.edu.exam.comment.dto.QuestionCommentResponse;
import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.comment.service.QuestionCommentService;
import com.edu.exam.common.response.PageResponse;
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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {QuestionCommentController.class, CommentInboxController.class})
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class QuestionCommentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuestionCommentService questionCommentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void studentCanPostAndReadCommentsButBlockedFromModerateEndpointsAndInbox() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID questionId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();

        when(questionCommentService.createComment(eq(questionId), any(), any())).thenReturn(
                new QuestionCommentResponse(
                        commentId,
                        questionId,
                        null,
                        new CommentAuthorResponse(student.getId(), "Student", null, UserRole.STUDENT),
                        "Thầy giải thích giúp em ạ?",
                        List.of(),
                        false,
                        false,
                        false,
                        0,
                        List.of(),
                        CommentStatus.ACTIVE,
                        null,
                        Instant.now(),
                        Instant.now()
                )
        );

        mockMvc.perform(post("/api/v1/questions/{qId}/comments", questionId)
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Thầy giải thích giúp em ạ?\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.author.role").value("STUDENT"));

        when(questionCommentService.listQuestionComments(eq(questionId), any(), any(), anyInt(), any(), any()))
                .thenReturn(PageResponse.<QuestionCommentResponse>builder()
                        .items(List.of())
                        .page(0)
                        .size(20)
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(false)
                        .build());

        mockMvc.perform(get("/api/v1/questions/{qId}/comments", questionId).with(user(student)))
                .andExpect(status().isOk());

        // Student blocked from pin, official, and teacher inbox
        mockMvc.perform(patch("/api/v1/questions/{qId}/comments/{cId}/pin", questionId, commentId)
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":true}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/questions/{qId}/comments/{cId}/official", questionId, commentId)
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":true}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/comments/inbox").with(user(student)))
                .andExpect(status().isForbidden());

        // Teacher allowed on inbox & pin
        when(questionCommentService.listInbox(any(), any(), any(), any(), any()))
                .thenReturn(PageResponse.<com.edu.exam.comment.dto.CommentInboxItemResponse>builder()
                        .items(List.of())
                        .page(0)
                        .size(20)
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(false)
                        .build());

        mockMvc.perform(get("/api/v1/comments/inbox").with(user(teacher)))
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
