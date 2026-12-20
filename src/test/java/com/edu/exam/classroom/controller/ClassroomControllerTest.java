package com.edu.exam.classroom.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.classroom.dto.ClassroomDetailResponse;
import com.edu.exam.classroom.dto.ClassroomMemberResponse;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import com.edu.exam.classroom.entity.ClassroomStatus;
import com.edu.exam.classroom.service.ClassroomService;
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

@WebMvcTest(controllers = ClassroomController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class ClassroomControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ClassroomService classroomService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void createClassroom_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID classroomId = UUID.randomUUID();
        String body = """
                { "name": "Toán 12A1", "subject": "Toán", "grade": "12" }
                """;

        when(classroomService.createClassroom(any(), any())).thenReturn(new ClassroomDetailResponse(
                classroomId, 1L, "Toán 12A1", null, "Toán", "12", null, null, null, null,
                "VEDU8K3M", true, true, null, ClassroomStatus.ACTIVE, teacher.getId(),
                ClassroomMemberRole.OWNER, 0, 1, 0, 0L, Instant.now(), Instant.now()
        ));

        mockMvc.perform(post("/api/v1/classrooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/classrooms")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/classrooms")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.joinCode").value("VEDU8K3M"))
                .andExpect(jsonPath("$.data.numericId").value(1));
    }

    @Test
    void joinClassroom_allowsStudentAndRejectsBlankCode() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UUID classroomId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        when(classroomService.joinClassroom(any(), any())).thenReturn(new ClassroomMemberResponse(
                memberId, classroomId, student.getId(), "student", "Test STUDENT",
                "student@exam.local", null, ClassroomMemberRole.STUDENT,
                ClassroomMemberStatus.PENDING, null, null, null, Instant.now()
        ));

        mockMvc.perform(post("/api/v1/classrooms/join")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/classrooms/join")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"VEDU8K3M\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void getClassroom_rejectsInvalidSortField() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        mockMvc.perform(get("/api/v1/classrooms?sortBy=passwordHash")
                        .with(user(teacher)))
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
