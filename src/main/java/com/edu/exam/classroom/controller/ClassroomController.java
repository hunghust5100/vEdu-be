package com.edu.exam.classroom.controller;

import com.edu.exam.classroom.dto.AddClassroomMemberRequest;
import com.edu.exam.classroom.dto.ClassroomDetailResponse;
import com.edu.exam.classroom.dto.ClassroomMemberResponse;
import com.edu.exam.classroom.dto.ClassroomSummaryResponse;
import com.edu.exam.classroom.dto.CreateClassroomRequest;
import com.edu.exam.classroom.dto.JoinClassroomRequest;
import com.edu.exam.classroom.dto.JoinCodeResponse;
import com.edu.exam.classroom.dto.UpdateClassroomMemberRequest;
import com.edu.exam.classroom.dto.UpdateClassroomRequest;
import com.edu.exam.classroom.dto.UpdateClassroomStatusRequest;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import com.edu.exam.classroom.entity.ClassroomStatus;
import com.edu.exam.classroom.service.ClassroomService;
import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý Lớp học, mã tham gia và danh sách thành viên (OWNER, CO_TEACHER, STUDENT).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX + "/classrooms")
@RequiredArgsConstructor
@Tag(name = "Classrooms", description = "Quản lý lớp học, mã tham gia và thành viên lớp")
public class ClassroomController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "numericId",
            "name",
            "code",
            "subject",
            "grade",
            "schoolYear",
            "status",
            "createdAt",
            "updatedAt"
    );

    private static final Set<String> ALLOWED_MEMBER_SORT_FIELDS = Set.of(
            "createdAt",
            "joinedAt",
            "memberRole",
            "status"
    );

    private final ClassroomService classroomService;

    @PostMapping
    @PreAuthorize("hasAuthority('CLASSROOM_CREATE')")
    @Operation(summary = "Tạo lớp học mới (tự gán người tạo làm OWNER)")
    public ResponseEntity<ApiResponse<ClassroomDetailResponse>> createClassroom(
            @Valid @RequestBody CreateClassroomRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ClassroomDetailResponse response = classroomService.createClassroom(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Classroom created successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Tìm kiếm và phân trang danh sách lớp học (GV/HS chỉ thấy lớp mình tham gia)")
    public ResponseEntity<ApiResponse<PageResponse<ClassroomSummaryResponse>>> searchClassrooms(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String grade,
            @RequestParam(required = false) String schoolYear,
            @RequestParam(required = false) ClassroomStatus status,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "numericId") String sortBy,
            @RequestParam(defaultValue = AppConstants.DEFAULT_SORT_DIRECTION) String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_SORT_FIELDS);
        return ResponseEntity.ok(ApiResponse.ok(classroomService.searchClassrooms(
                keyword, subject, grade, schoolYear, status, ownerId, pageable, principal
        )));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Lấy chi tiết lớp học theo UUID")
    public ResponseEntity<ApiResponse<ClassroomDetailResponse>> getClassroomById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(classroomService.getClassroomById(id, principal)));
    }

    @GetMapping("/by-number/{numericId}")
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Tra cứu nhanh lớp học theo ID số tăng dần từ 1")
    public ResponseEntity<ApiResponse<ClassroomDetailResponse>> getClassroomByNumericId(
            @PathVariable Long numericId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(classroomService.getClassroomByNumericId(numericId, principal)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CLASSROOM_UPDATE')")
    @Operation(summary = "Cập nhật thông tin và cấu hình lớp học")
    public ResponseEntity<ApiResponse<ClassroomDetailResponse>> updateClassroom(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateClassroomRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                classroomService.updateClassroom(id, request, principal),
                "Classroom updated successfully"
        ));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('CLASSROOM_UPDATE')")
    @Operation(summary = "Lưu trữ (ARCHIVED) hoặc khôi phục (ACTIVE) lớp học")
    public ResponseEntity<ApiResponse<ClassroomDetailResponse>> updateClassroomStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateClassroomStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                classroomService.updateClassroomStatus(id, request, principal),
                "Classroom status updated successfully"
        ));
    }

    @PostMapping("/{id}/join-code/rotate")
    @PreAuthorize("hasAuthority('CLASSROOM_MANAGE_MEMBERS')")
    @Operation(summary = "Xoay vòng mã tham gia lớp học mới")
    public ResponseEntity<ApiResponse<JoinCodeResponse>> rotateJoinCode(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                classroomService.rotateJoinCode(id, principal),
                "Classroom join code rotated successfully"
        ));
    }

    @PostMapping("/join")
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Tham gia lớp học bằng mã joinCode")
    public ResponseEntity<ApiResponse<ClassroomMemberResponse>> joinClassroom(
            @Valid @RequestBody JoinClassroomRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ClassroomMemberResponse response = classroomService.joinClassroom(request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Join request submitted successfully"));
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Danh sách thành viên lớp học có phân trang và bộ lọc")
    public ResponseEntity<ApiResponse<PageResponse<ClassroomMemberResponse>>> listMembers(
            @PathVariable UUID id,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ClassroomMemberRole memberRole,
            @RequestParam(required = false) ClassroomMemberStatus status,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_PAGE) int page,
            @RequestParam(defaultValue = "" + AppConstants.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir, ALLOWED_MEMBER_SORT_FIELDS);
        return ResponseEntity.ok(ApiResponse.ok(classroomService.listMembers(
                id, keyword, memberRole, status, pageable, principal
        )));
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasAuthority('CLASSROOM_MANAGE_MEMBERS')")
    @Operation(summary = "Thêm trực tiếp học sinh hoặc đồng giáo viên vào lớp bằng userId hoặc email/username")
    public ResponseEntity<ApiResponse<ClassroomMemberResponse>> addMember(
            @PathVariable UUID id,
            @Valid @RequestBody AddClassroomMemberRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ClassroomMemberResponse response = classroomService.addMember(id, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Member added successfully"));
    }

    @PatchMapping("/{id}/members/{memberId}")
    @PreAuthorize("hasAuthority('CLASSROOM_MANAGE_MEMBERS')")
    @Operation(summary = "Duyệt, từ chối hoặc đổi vai trò thành viên lớp")
    public ResponseEntity<ApiResponse<ClassroomMemberResponse>> updateMember(
            @PathVariable UUID id,
            @PathVariable UUID memberId,
            @Valid @RequestBody UpdateClassroomMemberRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                classroomService.updateMember(id, memberId, request, principal),
                "Member updated successfully"
        ));
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @PreAuthorize("hasAuthority('CLASSROOM_MANAGE_MEMBERS')")
    @Operation(summary = "Gỡ thành viên khỏi lớp học")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @PathVariable UUID id,
            @PathVariable UUID memberId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        classroomService.removeMember(id, memberId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Member removed successfully"));
    }

    @PostMapping("/{id}/leave")
    @PreAuthorize("hasAuthority('CLASSROOM_READ')")
    @Operation(summary = "Thành viên tự rời khỏi lớp học (chặn OWNER)")
    public ResponseEntity<ApiResponse<Void>> leaveClassroom(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        classroomService.leaveClassroom(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Left classroom successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CLASSROOM_DELETE')")
    @Operation(summary = "Xóa mềm lớp học (chặn nếu còn khóa học hoặc dữ liệu đang sử dụng)")
    public ResponseEntity<ApiResponse<Void>> deleteClassroom(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        classroomService.deleteClassroom(id, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Classroom deleted successfully"));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir, Set<String> allowedFields) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, AppConstants.MAX_SIZE);
        if (!allowedFields.contains(sortBy)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortBy field: '" + sortBy + "'");
        }
        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(sortDir.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Unsupported sortDir value: '" + sortDir + "'");
        }
        return PageRequest.of(safePage, safeSize, Sort.by(direction, sortBy));
    }
}
