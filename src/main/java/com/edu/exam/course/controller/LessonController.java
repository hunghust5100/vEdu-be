package com.edu.exam.course.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.course.dto.CourseDetailResponse.LessonSummaryInTreeResponse;
import com.edu.exam.course.dto.LessonDetailResponse;
import com.edu.exam.course.dto.LessonItemResponse;
import com.edu.exam.course.dto.LessonProgressResponse;
import com.edu.exam.course.dto.ReorderIdsRequest;
import com.edu.exam.course.dto.SaveLessonItemRequest;
import com.edu.exam.course.dto.SaveLessonRequest;
import com.edu.exam.course.dto.UpdateLessonStatusRequest;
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
 * REST Controller quản lý Bài học, Mục nội dung đa phương tiện/Đề thi và đánh dấu tiến độ học tập.
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX)
@RequiredArgsConstructor
@Tag(name = "Lessons", description = "Quản lý bài học, nội dung học tập, đề luyện tập và tiến độ")
public class LessonController {

    private final CourseService courseService;
    private final LessonProgressService lessonProgressService;

    @PostMapping("/courses/{courseId}/chapters/{chapterId}/lessons")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Tạo bài học mới trong chương")
    public ResponseEntity<ApiResponse<LessonDetailResponse>> createLesson(
            @PathVariable UUID courseId,
            @PathVariable UUID chapterId,
            @Valid @RequestBody SaveLessonRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        LessonDetailResponse response = courseService.createLesson(courseId, chapterId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Lesson created successfully"));
    }

    @PutMapping("/courses/{courseId}/chapters/{chapterId}/lessons/reorder")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự các bài học trong chương")
    public ResponseEntity<ApiResponse<List<LessonSummaryInTreeResponse>>> reorderLessons(
            @PathVariable UUID courseId,
            @PathVariable UUID chapterId,
            @Valid @RequestBody ReorderIdsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.reorderLessons(courseId, chapterId, request, principal),
                "Lessons reordered successfully"
        ));
    }

    @GetMapping("/lessons/{lessonId}")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Chi tiết bài học kèm nội dung đã resolve Presigned URL và LessonExamBriefResponse")
    public ResponseEntity<ApiResponse<LessonDetailResponse>> getLessonById(
            @PathVariable UUID lessonId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(courseService.getLessonById(lessonId, principal)));
    }

    @PutMapping("/lessons/{lessonId}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Cập nhật thông tin bài học và quy tắc mở khóa (unlockRule)")
    public ResponseEntity<ApiResponse<LessonDetailResponse>> updateLesson(
            @PathVariable UUID lessonId,
            @Valid @RequestBody SaveLessonRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateLesson(lessonId, request, principal),
                "Lesson updated successfully"
        ));
    }

    @PatchMapping("/lessons/{lessonId}/status")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Chuyển trạng thái bài học (DRAFT / PUBLISHED)")
    public ResponseEntity<ApiResponse<LessonDetailResponse>> updateLessonStatus(
            @PathVariable UUID lessonId,
            @Valid @RequestBody UpdateLessonStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateLessonStatus(lessonId, request, principal),
                "Lesson status updated successfully"
        ));
    }

    @DeleteMapping("/lessons/{lessonId}")
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    @Operation(summary = "Xóa mềm bài học")
    public ResponseEntity<ApiResponse<Void>> deleteLesson(
            @PathVariable UUID lessonId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        courseService.deleteLesson(lessonId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Lesson deleted successfully"));
    }

    @PostMapping("/lessons/{lessonId}/items")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Thêm mục nội dung (RICH_CONTENT / VIDEO / DOCUMENT / PRACTICE_EXAM) vào bài học")
    public ResponseEntity<ApiResponse<LessonItemResponse>> addLessonItem(
            @PathVariable UUID lessonId,
            @Valid @RequestBody SaveLessonItemRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        LessonItemResponse response = courseService.addLessonItem(lessonId, request, principal);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Lesson item created successfully"));
    }

    @PutMapping("/lessons/{lessonId}/items/{itemId}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Cập nhật mục nội dung trong bài học")
    public ResponseEntity<ApiResponse<LessonItemResponse>> updateLessonItem(
            @PathVariable UUID lessonId,
            @PathVariable UUID itemId,
            @Valid @RequestBody SaveLessonItemRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.updateLessonItem(lessonId, itemId, request, principal),
                "Lesson item updated successfully"
        ));
    }

    @PutMapping("/lessons/{lessonId}/items/reorder")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Sắp xếp lại thứ tự các mục trong bài học")
    public ResponseEntity<ApiResponse<List<LessonItemResponse>>> reorderLessonItems(
            @PathVariable UUID lessonId,
            @Valid @RequestBody ReorderIdsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                courseService.reorderLessonItems(lessonId, request, principal),
                "Lesson items reordered successfully"
        ));
    }

    @DeleteMapping("/lessons/{lessonId}/items/{itemId}")
    @PreAuthorize("hasAuthority('COURSE_UPDATE')")
    @Operation(summary = "Xóa mềm mục nội dung khỏi bài học")
    public ResponseEntity<ApiResponse<Void>> deleteLessonItem(
            @PathVariable UUID lessonId,
            @PathVariable UUID itemId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        courseService.deleteLessonItem(lessonId, itemId, principal);
        return ResponseEntity.ok(ApiResponse.okMessage("Lesson item deleted successfully"));
    }

    @PostMapping("/lessons/{lessonId}/items/{itemId}/complete")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Đánh dấu hoàn thành mục nội dung và cập nhật tiến độ bài học")
    public ResponseEntity<ApiResponse<LessonProgressResponse>> completeLessonItem(
            @PathVariable UUID lessonId,
            @PathVariable UUID itemId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lessonProgressService.completeLessonItem(lessonId, itemId, principal),
                "Lesson item marked as completed"
        ));
    }

    @DeleteMapping("/lessons/{lessonId}/items/{itemId}/complete")
    @PreAuthorize("hasAuthority('COURSE_READ')")
    @Operation(summary = "Bỏ đánh dấu hoàn thành mục nội dung và cập nhật lại tiến độ bài học")
    public ResponseEntity<ApiResponse<LessonProgressResponse>> uncompleteLessonItem(
            @PathVariable UUID lessonId,
            @PathVariable UUID itemId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                lessonProgressService.uncompleteLessonItem(lessonId, itemId, principal),
                "Lesson item completion removed"
        ));
    }
}
