package com.edu.exam.ocr.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.ocr.dto.OcrJobResponse;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.service.OcrJobService;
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

@WebMvcTest(controllers = {OcrController.class, AiWebhookController.class})
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class OcrControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OcrJobService ocrJobService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void submitOcrJob_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();
        String body = "{\"sourceFileId\":\"" + fileId + "\"}";

        mockMvc.perform(post("/api/v1/ocr/jobs")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        UUID jobId = UUID.randomUUID();
        when(ocrJobService.submitOcrJob(any(), any())).thenReturn(new OcrJobResponse(
                jobId, UUID.randomUUID(), fileId, "exam.pdf", "ocr", "default", "llm", "gemini",
                OcrJobStatus.QUEUED, false, null, List.of(), null, 0, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, null, null, null, null,
                teacher.getId(), Instant.now(), Instant.now(), null
        ));

        mockMvc.perform(post("/api/v1/ocr/jobs")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("QUEUED"));
    }

    @Test
    void webhookEndpoint_allowsNoJwtAndReturns401OnBadSignatureAnd200OnValidSignature() throws Exception {
        doThrow(new AppException(ErrorCode.WEBHOOK_SIGNATURE_INVALID))
                .when(ocrJobService).handleAiWebhook(any(), any(), any());

        mockMvc.perform(post("/api/v1/webhooks/ai-service")
                        .header("X-Webhook-Signature", "sha256=wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"job.completed\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("WEBHOOK_SIGNATURE_INVALID"));

        doNothing().when(ocrJobService).handleAiWebhook(any(), any(), any());

        mockMvc.perform(post("/api/v1/webhooks/ai-service")
                        .header("X-Webhook-Signature", "sha256=valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"job.completed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void getOcrJobLogs_blocksTeacherAndAllowsAdmin() throws Exception {
        UUID jobId = UUID.randomUUID();
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UserPrincipal admin = createPrincipal(UserRole.ADMIN);
        when(ocrJobService.getOcrJobLogs(any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/ocr/jobs/{id}/logs", jobId)
                        .with(user(teacher)))
                .andExpect(status().isForbidden());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/ocr/jobs/{id}/logs", jobId)
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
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
