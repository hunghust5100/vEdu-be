package com.edu.exam.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.course.dto.CourseDetailResponse;
import com.edu.exam.course.dto.CourseSummaryResponse;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.service.CourseService;
import com.edu.exam.course.service.LessonProgressService;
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

@WebMvcTest(controllers = CourseController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class CourseControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CourseService courseService;
    @MockitoBean private LessonProgressService lessonProgressService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void createCourse_blocksStudentAndAllowsTeacher() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID classroomId = UUID.randomUUID();
        UUID courseId = UUID.randomUUID();
        String body = """
                { "title": "Giải tích 12", "description": "Ôn thi THPT" }
                """;

        when(courseService.createCourse(any(), any(), any())).thenReturn(new CourseSummaryResponse(
                courseId, 1L, classroomId, "Giải tích 12", "Ôn thi THPT", null, null,
                0, CourseStatus.DRAFT, teacher.getId(), 0, 0, 0, 0, Instant.now(), Instant.now()
        ));

        mockMvc.perform(post("/api/v1/classrooms/" + classroomId + "/courses")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/classrooms/" + classroomId + "/courses")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Giải tích 12"));
    }

    @Test
    void getCourse_allowsStudentAndBlocksProgressOverview() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UUID courseId = UUID.randomUUID();

        when(courseService.getCourseById(any(), any())).thenReturn(new CourseDetailResponse(
                courseId, 1L, UUID.randomUUID(), "Giải tích 12", null, null, null,
                0, CourseStatus.PUBLISHED, UUID.randomUUID(), 0L, 0, 0, 0,
                List.of(), Instant.now(), Instant.now()
        ));

        mockMvc.perform(get("/api/v1/courses/" + courseId).with(user(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/courses/" + courseId + "/progress").with(user(student)))
                .andExpect(status().isForbidden());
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
