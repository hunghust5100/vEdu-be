package com.edu.exam.course.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.course.dto.CloneCourseRequest;
import com.edu.exam.course.dto.CourseChapterResponse;
import com.edu.exam.course.dto.CourseDetailResponse;
import com.edu.exam.course.dto.CourseProgressOverviewResponse;
import com.edu.exam.course.dto.CourseSummaryResponse;
import com.edu.exam.course.dto.CreateCourseRequest;
import com.edu.exam.course.dto.ReorderIdsRequest;
import com.edu.exam.course.dto.SaveChapterRequest;
import com.edu.exam.course.dto.UpdateCourseRequest;
import com.edu.exam.course.dto.UpdateCourseStatusRequest;
import com.edu.exam.course.service.CourseService;
import com.edu.exam.course.service.LessonProgressService;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller quản lý Khóa học, Chương và tổng quan tiến độ học sinh trong khóa.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX)
@RequiredArgsConstructor
@Tag(name = "Courses", description = "Quản lý khóa học, chương và tiến độ học tập theo lớp")
public class CourseController {

    private final CourseService courseService;
    private final LessonProgressService lessonProgressService;

    @PostMapping("/classrooms/{classroomId}/courses")
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    @Operation(summary = "Tạo khóa học mới trong lớp học")
    public ResponseEntity<ApiResponse<CourseSummaryResponse>> createCourse(
            @PathVariable UUID classroomId,
            @Valid @RequestBody CreateCourseRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        CourseSummaryResponse response = courseService.createCourse(classroomId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Course created successfully"));
    }

    @GetMapping("/classrooms/{classroomId}/courses")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Danh sách khóa học của lớp (HS chỉ thấy khóa PUBLISHED)")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> listCoursesByClassroom(
            @PathVariable UUID classroomId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(courseService.listCoursesByClassroom(classroomId, principal)));
    }

    @PutMapping("/classrooms/{classroomId}/courses/reorder")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự khóa học trong lớp")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> reorderCourses(
            @PathVariable UUID classroomId,
            @Valid @RequestBody ReorderIdsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.reorderCourses(classroomId, request, principal),
                "Courses reordered successfully"
        ));
    }

    @GetMapping("/courses/{courseId}")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Xem chi tiết khóa học kèm cây Chương → Bài học và tiến độ cá nhân")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> getCourseById(
            @PathVariable UUID courseId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(courseService.getCourseById(courseId, principal)));
    }

    @GetMapping("/courses/by-number/{numericId}")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Tra cứu nhanh khóa học theo ID số tăng dần từ 1")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> getCourseByNumericId(
            @PathVariable Long numericId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(courseService.getCourseByNumericId(numericId, principal)));
    }

    @PutMapping("/courses/{courseId}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Cập nhật thông tin khóa học")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> updateCourse(
            @PathVariable UUID courseId,
            @Valid @RequestBody UpdateCourseRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateCourse(courseId, request, principal),
                "Course updated successfully"
        ));
    }

    @PatchMapping("/courses/{courseId}/status")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Chuyển trạng thái khóa học (DRAFT / PUBLISHED / ARCHIVED)")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> updateCourseStatus(
            @PathVariable UUID courseId,
            @Valid @RequestBody UpdateCourseStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateCourseStatus(courseId, request, principal),
                "Course status updated successfully"
        ));
    }

    @PostMapping("/courses/{courseId}/clone")
    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    @Operation(summary = "Nhân bản khóa học (toàn bộ chương, bài học, nội dung và remap unlockRule) sang lớp khác")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> cloneCourse(
            @PathVariable UUID courseId,
            @Valid @RequestBody CloneCourseRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        CourseDetailResponse response = courseService.cloneCourse(courseId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Course cloned successfully"));
    }

    @DeleteMapping("/courses/{courseId}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    @Operation(summary = "Xóa mềm khóa học")
    public ResponseEntity<ApiResponse<Void>> deleteCourse(
            @PathVariable UUID courseId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        courseService.deleteCourse(courseId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Course deleted successfully"));
    }

    @PostMapping("/courses/{courseId}/chapters")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Thêm chương mới vào khóa học")
    public ResponseEntity<ApiResponse<CourseChapterResponse>> addChapter(
            @PathVariable UUID courseId,
            @Valid @RequestBody SaveChapterRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        CourseChapterResponse response = courseService.addChapter(courseId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Chapter created successfully"));
    }

    @PutMapping("/courses/{courseId}/chapters/{chapterId}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Cập nhật thông tin chương")
    public ResponseEntity<ApiResponse<CourseChapterResponse>> updateChapter(
            @PathVariable UUID courseId,
            @PathVariable UUID chapterId,
            @Valid @RequestBody SaveChapterRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateChapter(courseId, chapterId, request, principal),
                "Chapter updated successfully"
        ));
    }

    @PutMapping("/courses/{courseId}/chapters/reorder")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự các chương trong khóa học")
    public ResponseEntity<ApiResponse<List<CourseChapterResponse>>> reorderChapters(
            @PathVariable UUID courseId,
            @Valid @RequestBody ReorderIdsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.reorderChapters(courseId, request, principal),
                "Chapters reordered successfully"
        ));
    }

    @DeleteMapping("/courses/{courseId}/chapters/{chapterId}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    @Operation(summary = "Xóa mềm chương (và các bài học thuộc chương)")
    public ResponseEntity<ApiResponse<Void>> deleteChapter(
            @PathVariable UUID courseId,
            @PathVariable UUID chapterId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        courseService.deleteChapter(courseId, chapterId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Chapter deleted successfully"));
    }

    @GetMapping("/courses/{courseId}/progress")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Tổng quan tiến độ hoàn thành khóa học của toàn bộ học sinh trong lớp (GV)")
    public ResponseEntity<ApiResponse<CourseProgressOverviewResponse>> getCourseProgress(
            @PathVariable UUID courseId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lessonProgressService.getCourseProgressOverview(courseId, principal)
        ));
    }
}
