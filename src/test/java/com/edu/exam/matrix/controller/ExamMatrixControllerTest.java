package com.edu.exam.matrix.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.dto.ExamFullResponse;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.matrix.dto.ExamMatrixResponse;
import com.edu.exam.matrix.dto.GeneratedExamFromMatrixResponse;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import com.edu.exam.matrix.service.ExamMatrixService;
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

@WebMvcTest(controllers = ExamMatrixController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class ExamMatrixControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ExamMatrixService examMatrixService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void endpoints_blockStudentAndAllowTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID matrixId = UUID.randomUUID();

        String validBody = """
                {
                  "title": "Ma trận Toán 12",
                  "subject": "Toán",
                  "grade": "12",
                  "sections": [
                    {
                      "label": "Phần I",
                      "cells": [
                        { "itemKind": "SINGLE_QUESTION", "count": 5, "difficulty": 2 }
                      ]
                    }
                  ]
                }
                """;

        // STUDENT bị chặn 403 trên tất cả nhóm endpoint
        mockMvc.perform(post("/api/v1/exam-matrices")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exam-matrices").with(user(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exam-matrices/bank-summary").with(user(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exam-matrices/" + matrixId + "/generate").with(user(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/exam-matrices/" + matrixId).with(user(student)))
                .andExpect(status().isForbidden());

        // TEACHER thao tác create / update / delete / generate
        when(examMatrixService.createMatrix(any(), any())).thenReturn(new ExamMatrixResponse(
                matrixId, 1L, "Ma trận Toán 12", null, "Toán", "12", null, null, null, "vi",
                90, BigDecimal.TEN, null, null, List.of(), 5, 0, 5, 5,
                ExamMatrixStatus.ACTIVE, ContentVisibility.PRIVATE, teacher.getId(), 0L,
                Instant.now(), Instant.now()
        ));
        mockMvc.perform(post("/api/v1/exam-matrices")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.numericId").value(1));

        when(examMatrixService.updateMatrix(eq(matrixId), any(), any())).thenReturn(new ExamMatrixResponse(
                matrixId, 1L, "Ma trận Toán 12", null, "Toán", "12", null, null, null, "vi",
                90, BigDecimal.TEN, null, null, List.of(), 5, 0, 5, 5,
                ExamMatrixStatus.ARCHIVED, ContentVisibility.PRIVATE, teacher.getId(), 1L,
                Instant.now(), Instant.now()
        ));
        mockMvc.perform(put("/api/v1/exam-matrices/" + matrixId)
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));

        UUID examId = UUID.randomUUID();
        when(examMatrixService.generateFromSavedMatrix(eq(matrixId), any(), any())).thenReturn(
                new GeneratedExamFromMatrixResponse(
                        42L,
                        new ExamFullResponse(
                                examId, 9L, "Đề Toán", "Toán", "12", null, null, null, null, "vi",
                                90, BigDecimal.TEN, 5, null, null, null, null, matrixId, true, false,
                                ExamStatus.DRAFT, ContentVisibility.PRIVATE, teacher.getId(), 0L,
                                List.of(), Instant.now(), Instant.now()
                        ),
                        List.of(),
                        List.of()
                )
        );
        mockMvc.perform(post("/api/v1/exam-matrices/" + matrixId + "/generate")
                        .with(user(teacher)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.seed").value(42))
                .andExpect(jsonPath("$.data.exam.sourceMatrixId").value(matrixId.toString()));

        mockMvc.perform(delete("/api/v1/exam-matrices/" + matrixId).with(user(teacher)))
                .andExpect(status().isOk());
    }

    @Test
    void createMatrix_rejectsInvalidPayloads() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);

        // sections rỗng
        mockMvc.perform(post("/api/v1/exam-matrices")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Empty", "sections": [] }
                                """))
                .andExpect(status().isBadRequest());

        // count <= 0
        mockMvc.perform(post("/api/v1/exam-matrices")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Bad count",
                                  "sections": [
                                    { "cells": [ { "itemKind": "SINGLE_QUESTION", "count": 0 } ] }
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        // difficulty = 5 (ngoài 1..4)
        mockMvc.perform(post("/api/v1/exam-matrices")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Bad difficulty",
                                  "sections": [
                                    { "cells": [ { "itemKind": "SINGLE_QUESTION", "count": 1, "difficulty": 5 } ] }
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());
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
