package com.edu.exam.outbox.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.exception.GlobalExceptionHandler;
import com.edu.exam.outbox.dto.OutboxEventResponse;
import com.edu.exam.outbox.dto.OutboxStatsResponse;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxRelayService;
import com.edu.exam.outbox.service.OutboxService;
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
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = OutboxAdminController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class OutboxAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OutboxService outboxService;

    @MockitoBean
    private OutboxRelayService outboxRelayService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void statsEndpoint_blocksTeacherAndStudentAndAllowsAdmin() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal admin = createPrincipal(UserRole.ADMIN);

        mockMvc.perform(get("/api/v1/admin/outbox/stats").with(user(teacher)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/outbox/stats").with(user(student)))
                .andExpect(status().isForbidden());

        when(outboxService.getStats()).thenReturn(new OutboxStatsResponse(1L, 0L, 12L, 2L));

        mockMvc.perform(get("/api/v1/admin/outbox/stats").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending").value(1))
                .andExpect(jsonPath("$.data.processed").value(12))
                .andExpect(jsonPath("$.data.dead").value(2));
    }

    @Test
    void retryAndRelayNow_allowAdmin() throws Exception {
        UserPrincipal admin = createPrincipal(UserRole.ADMIN);
        UUID eventId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();

        when(outboxService.retryDeadEvent(eventId)).thenReturn(new OutboxEventResponse(
                eventId, "OCR_JOB", aggregateId, OutboxEventType.OCR_JOB_DISPATCH,
                Map.of(), OutboxEventStatus.PENDING, 0, 5, Instant.now(),
                null, null, null, Instant.now(), Instant.now()
        ));
        when(outboxRelayService.relayDueEvents()).thenReturn(3);

        mockMvc.perform(post("/api/v1/admin/outbox/{id}/retry", eventId).with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(post("/api/v1/admin/outbox/relay-now").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.processedCount").value(3));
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
