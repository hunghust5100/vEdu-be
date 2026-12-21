package com.edu.exam.storage.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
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
import com.edu.exam.storage.dto.FileResponse;
import com.edu.exam.storage.dto.PresignDownloadResponse;
import com.edu.exam.storage.dto.PresignUploadResponse;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.FileVisibility;
import com.edu.exam.storage.provider.DownloadedObject;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.storage.service.FileStorageService.FileDownloadPayload;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(controllers = FileController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class FileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileStorageService fileStorageService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private TokenStoreService tokenStoreService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void uploadFile_requiresAuthentication() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "exam.pdf", "application/pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)
        );

        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("category", "EXAM_DOCUMENT"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void uploadFile_returnsCreatedForTeacher() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();
        FileResponse response = new FileResponse(
                fileId,
                "exam.pdf",
                "application/pdf",
                8L,
                "0".repeat(64),
                "etag-1",
                FileCategory.EXAM_DOCUMENT,
                FileVisibility.PRIVATE,
                FileStatus.ACTIVE,
                teacher.getId(),
                Instant.now(),
                Instant.now()
        );

        when(fileStorageService.uploadFile(any(), eq(FileCategory.EXAM_DOCUMENT), eq(FileVisibility.PRIVATE), any()))
                .thenReturn(response);

        MockMultipartFile file = new MockMultipartFile(
                "file", "exam.pdf", "application/pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)
        );

        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("category", "EXAM_DOCUMENT")
                        .with(user(teacher)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(fileId.toString()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void presignUpload_validatesRequestBodyAndReturnsCreated() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();
        when(fileStorageService.createPresignedUpload(any(), any()))
                .thenReturn(new PresignUploadResponse(
                        fileId,
                        "http://localhost:9000/exam-files/test.pdf?sig=1",
                        "PUT",
                        Map.of("Content-Type", "application/pdf"),
                        Instant.now().plusSeconds(600)
                ));

        mockMvc.perform(post("/api/v1/files/presign-upload")
                        .with(user(teacher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "filename": "exam.pdf",
                                  "contentType": "application/pdf",
                                  "sizeBytes": 1024,
                                  "category": "EXAM_DOCUMENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fileId").value(fileId.toString()))
                .andExpect(jsonPath("$.data.method").value("PUT"));
    }

    @Test
    void presignDownload_returnsPresignedUrl() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();
        when(fileStorageService.generatePresignedDownload(eq(fileId), eq(true), eq(300L), any()))
                .thenReturn(new PresignDownloadResponse(
                        fileId,
                        "exam.pdf",
                        "application/pdf",
                        1024L,
                        "http://localhost:9000/exam-files/exam.pdf?sig=2",
                        Instant.now().plusSeconds(300)
                ));

        mockMvc.perform(get("/api/v1/files/{id}/presign-download", fileId)
                        .param("inline", "true")
                        .param("ttlSeconds", "300")
                        .with(user(teacher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.downloadUrl").value("http://localhost:9000/exam-files/exam.pdf?sig=2"));
    }

    @Test
    void downloadFile_streamsContentWithHeaders() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();
        byte[] pdfBytes = "%PDF-1.7\nhello".getBytes(StandardCharsets.US_ASCII);
        FileDownloadPayload payload = new FileDownloadPayload(
                fileId,
                "DeThi.pdf",
                "application/pdf",
                pdfBytes.length,
                "etag-xyz",
                new DownloadedObject(new ByteArrayInputStream(pdfBytes), "application/pdf", pdfBytes.length, "etag-xyz")
        );

        when(fileStorageService.downloadFile(eq(fileId), any())).thenReturn(payload);

        MvcResult mvcResult = mockMvc.perform(get("/api/v1/files/{id}/download", fileId)
                        .with(user(teacher)))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("ETag", "\"etag-xyz\""))
                .andExpect(content().bytes(pdfBytes));
    }

    @Test
    void downloadPublicFile_allowsUnauthenticatedWithCacheHeaders() throws Exception {
        UUID fileId = UUID.randomUUID();
        byte[] imgBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        FileDownloadPayload payload = new FileDownloadPayload(
                fileId,
                "avatar.png",
                "image/png",
                imgBytes.length,
                "etag-pub",
                new DownloadedObject(new ByteArrayInputStream(imgBytes), "image/png", imgBytes.length, "etag-pub")
        );

        when(fileStorageService.downloadPublicFile(fileId)).thenReturn(payload);

        MvcResult mvcResult = mockMvc.perform(get("/api/v1/files/public/{id}", fileId))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("ETag", "\"etag-pub\""))
                .andExpect(content().bytes(imgBytes));
    }

    @Test
    void deleteFile_returnsOkMessage() throws Exception {
        UserPrincipal teacher = createPrincipal(UserRole.TEACHER);
        UUID fileId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/files/{id}", fileId)
                        .with(user(teacher)))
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
