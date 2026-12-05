package com.edu.exam.security;

import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Xử lý phản hồi JSON chuẩn {@link ApiResponse} cho các lỗi chưa xác thực (401) tại tầng Filter.
 */
@Component
@RequiredArgsConstructor
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        writeJsonError(
                response,
                jsonMapper,
                ErrorCode.UNAUTHORIZED,
                ErrorCode.UNAUTHORIZED.getMessage(),
                request.getRequestURI()
        );
    }

    public static void writeJsonError(
            HttpServletResponse response,
            JsonMapper jsonMapper,
            ErrorCode errorCode,
            String message,
            String path
    ) throws IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiResponse<Void> body = ApiResponse.error(errorCode, message, path);
        jsonMapper.writeValue(response.getOutputStream(), body);
    }
}
