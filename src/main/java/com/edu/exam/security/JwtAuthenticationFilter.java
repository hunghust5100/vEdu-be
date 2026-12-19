package com.edu.exam.security;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.token.JwtClaims;
import com.edu.exam.security.token.JwtService;
import com.edu.exam.security.token.TokenStoreService;
import com.edu.exam.user.entity.UserStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bộ lọc xác thực JWT Bearer cho mỗi HTTP request, kiểm tra chữ ký, blacklist và trạng thái tài khoản.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Set<String> PUBLIC_AUTH_POST_PATHS = Set.of(
            AppConstants.API_V1_PREFIX + "/auth/register",
            AppConstants.API_V1_PREFIX + "/auth/login",
            AppConstants.API_V1_PREFIX + "/auth/refresh",
            AppConstants.API_V1_PREFIX + "/webhooks/ai-service"
    );

    private final JwtService jwtService;
    private final TokenStoreService tokenStoreService;
    private final CustomUserDetailsService customUserDetailsService;
    private final JsonMapper jsonMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        if (HttpMethod.POST.matches(request.getMethod()) && PUBLIC_AUTH_POST_PATHS.contains(path)) {
            return true;
        }
        if (HttpMethod.GET.matches(request.getMethod())
                && ("/actuator/health".equals(path) || path.startsWith("/actuator/health/"))) {
            return true;
        }
        return path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || "/error".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(AppConstants.AUTHORIZATION_HEADER);
        if (authHeader == null || !authHeader.startsWith(AppConstants.BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(AppConstants.BEARER_PREFIX.length()).trim();
        try {
            JwtClaims claims = jwtService.parseAndVerify(token, JwtService.TOKEN_TYPE_ACCESS);
            if (tokenStoreService.isAccessTokenBlacklisted(claims.jti())) {
                throw new AppException(ErrorCode.AUTH_INVALID_TOKEN, "Token has been revoked");
            }
            if (tokenStoreService.isTokenIssuedBeforeCutoff(claims.userId(), claims.issuedAt())) {
                throw new AppException(ErrorCode.AUTH_INVALID_TOKEN, "Token has been invalidated");
            }

            UserPrincipal principal = customUserDetailsService.loadUserById(claims.userId());
            if (principal.getStatus() == UserStatus.LOCKED) {
                throw new AppException(ErrorCode.AUTH_ACCOUNT_LOCKED);
            }
            if (principal.getStatus() != UserStatus.ACTIVE) {
                throw new AppException(ErrorCode.AUTH_ACCOUNT_DISABLED);
            }

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    principal.getAuthorities()
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (AppException ex) {
            SecurityContextHolder.clearContext();
            CustomAuthenticationEntryPoint.writeJsonError(
                    response,
                    jsonMapper,
                    ex.getErrorCode(),
                    ex.getMessage(),
                    request.getRequestURI()
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
