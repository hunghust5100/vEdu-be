package com.edu.exam.auth.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.exception.ResourceNotFoundException;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller dùng để kiểm thử phân quyền RBAC theo vai trò/quyền và xử lý ngoại lệ tập trung.
 */
@Profile("!prod")
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/test-rbac")
@Tag(name = "RBAC & Exception Test", description = "Controller kiểm thử phân quyền RBAC và xử lý ngoại lệ")
public class RbacTestController {

    public record ValidationTestRequest(
            @NotBlank(message = "Name is required")
            String name,

            @NotNull(message = "Age is required")
            @Min(value = 1, message = "Age must be at least 1")
            Integer age
    ) {
    }

    public record PrincipalSummary(
            UUID id,
            String username,
            String role,
            List<String> authorities
    ) {
    }

    @GetMapping("/public")
    @Operation(summary = "Endpoint công khai không yêu cầu JWT")
    public ResponseEntity<ApiResponse<String>> publicEndpoint() {
        return ResponseEntity.ok(ApiResponse.ok("Public endpoint accessible"));
    }

    @GetMapping("/authenticated")
    @Operation(summary = "Endpoint yêu cầu đã xác thực (mọi vai trò)")
    public ResponseEntity<ApiResponse<PrincipalSummary>> authenticatedEndpoint(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        List<String> authorities = principal.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .sorted()
                .toList();
        PrincipalSummary summary = new PrincipalSummary(
                principal.getId(),
                principal.getUsername(),
                principal.getRole().name(),
                authorities
        );
        return ResponseEntity.ok(ApiResponse.ok(summary));
    }

    @GetMapping("/admin-only")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Chỉ cho phép ADMIN")
    public ResponseEntity<ApiResponse<String>> adminOnly() {
        return ResponseEntity.ok(ApiResponse.ok("Admin access granted"));
    }

    @GetMapping("/teacher-only")
    @PreAuthorize("hasRole('TEACHER')")
    @Operation(summary = "Chỉ cho phép TEACHER")
    public ResponseEntity<ApiResponse<String>> teacherOnly() {
        return ResponseEntity.ok(ApiResponse.ok("Teacher access granted"));
    }

    @GetMapping("/student-only")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Chỉ cho phép STUDENT")
    public ResponseEntity<ApiResponse<String>> studentOnly() {
        return ResponseEntity.ok(ApiResponse.ok("Student access granted"));
    }

    @GetMapping("/teacher-or-admin")
    @PreAuthorize("hasAnyRole('ADMIN', 'TEACHER')")
    @Operation(summary = "Cho phép ADMIN hoặc TEACHER")
    public ResponseEntity<ApiResponse<String>> teacherOrAdmin() {
        return ResponseEntity.ok(ApiResponse.ok("Teacher or Admin access granted"));
    }

    @GetMapping("/permission/exam-create")
    @PreAuthorize("hasAuthority('EXAM_CREATE')")
    @Operation(summary = "Yêu cầu quyền EXAM_CREATE (ADMIN, TEACHER)")
    public ResponseEntity<ApiResponse<String>> permissionExamCreate() {
        return ResponseEntity.ok(ApiResponse.ok("EXAM_CREATE granted"));
    }

    @GetMapping("/permission/exam-read")
    @PreAuthorize("hasAuthority('EXAM_READ')")
    @Operation(summary = "Yêu cầu quyền EXAM_READ (ADMIN, TEACHER, STUDENT)")
    public ResponseEntity<ApiResponse<String>> permissionExamRead() {
        return ResponseEntity.ok(ApiResponse.ok("EXAM_READ granted"));
    }

    @GetMapping("/permission/user-delete")
    @PreAuthorize("hasAuthority('USER_DELETE')")
    @Operation(summary = "Yêu cầu quyền USER_DELETE (chỉ ADMIN)")
    public ResponseEntity<ApiResponse<String>> permissionUserDelete() {
        return ResponseEntity.ok(ApiResponse.ok("USER_DELETE granted"));
    }

    @GetMapping("/error/not-found")
    @Operation(summary = "Giả lập ngoại lệ ResourceNotFoundException (404)")
    public ResponseEntity<ApiResponse<Void>> throwNotFound() {
        throw new ResourceNotFoundException("DemoResource", "id", "999");
    }

    @GetMapping("/error/business")
    @Operation(summary = "Giả lập ngoại lệ AppException (409)")
    public ResponseEntity<ApiResponse<Void>> throwBusinessConflict() {
        throw new AppException(ErrorCode.CONFLICT, "Simulated business conflict");
    }

    @PostMapping("/error/validation")
    @Operation(summary = "Kiểm tra lỗi validation DTO (400)")
    public ResponseEntity<ApiResponse<ValidationTestRequest>> testValidation(
            @Valid @RequestBody ValidationTestRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(request));
    }

    @GetMapping("/error/unexpected")
    @Operation(summary = "Giả lập ngoại lệ hệ thống không mong muốn (500)")
    public ResponseEntity<ApiResponse<Void>> throwUnexpected() {
        throw new RuntimeException("Sensitive internal error detail");
    }
}
