package com.edu.exam.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.exam.course.dto.LessonProgressResponse;
import com.edu.exam.course.entity.LessonProgressStatus;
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

@WebMvcTest(controllers = LessonController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class LessonControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CourseService courseService;
    @MockitoBean private LessonProgressService lessonProgressService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private TokenStoreService tokenStoreService;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    @Test
    void completeLessonItem_allowsStudentAndBlocksAddItem() throws Exception {
        UserPrincipal student = createPrincipal(UserRole.STUDENT);
        UUID lessonId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        when(lessonProgressService.completeLessonItem(any(), any(), any()))
                .thenReturn(new LessonProgressResponse(
                        lessonId, UUID.randomUUID(), student.getId(),
                        LessonProgressStatus.COMPLETED, 100, List.of(itemId),
                        Instant.now(), Instant.now()
                ));

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/items/" + itemId + "/complete")
                        .with(user(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.completionPercent").value(100));

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/items")
                        .with(user(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "itemType": "RICH_CONTENT", "title": "Hack", "contentBlocks": [{"type":"text","text":"hi"}] }
                                """))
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
