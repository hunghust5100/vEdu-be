package com.edu.exam.course.service;

import com.edu.exam.course.dto.CloneCourseRequest;
import com.edu.exam.course.dto.CourseChapterResponse;
import com.edu.exam.course.dto.CourseDetailResponse;
import com.edu.exam.course.dto.CourseSummaryResponse;
import com.edu.exam.course.dto.CreateCourseRequest;
import com.edu.exam.course.dto.LessonDetailResponse;
import com.edu.exam.course.dto.LessonItemResponse;
import com.edu.exam.course.dto.ReorderIdsRequest;
import com.edu.exam.course.dto.SaveChapterRequest;
import com.edu.exam.course.dto.SaveLessonItemRequest;
import com.edu.exam.course.dto.SaveLessonRequest;
import com.edu.exam.course.dto.UpdateCourseRequest;
import com.edu.exam.course.dto.UpdateCourseStatusRequest;
import com.edu.exam.course.dto.UpdateLessonStatusRequest;
import com.edu.exam.security.UserPrincipal;
import java.util.List;
import java.util.UUID;

/**
 * Hợp đồng nghiệp vụ quản trị phân cấp Khóa học → Chương → Bài học → Mục nội dung / Đề thi.
 */
public interface CourseService {

    CourseSummaryResponse createCourse(UUID classroomId, CreateCourseRequest request, UserPrincipal actor);

    List<CourseSummaryResponse> listCoursesByClassroom(UUID classroomId, UserPrincipal actor);

    List<CourseSummaryResponse> reorderCourses(UUID classroomId, ReorderIdsRequest request, UserPrincipal actor);

    CourseDetailResponse getCourseById(UUID courseId, UserPrincipal actor);

    CourseDetailResponse getCourseByNumericId(Long numericId, UserPrincipal actor);

    CourseDetailResponse updateCourse(UUID courseId, UpdateCourseRequest request, UserPrincipal actor);

    CourseDetailResponse updateCourseStatus(UUID courseId, UpdateCourseStatusRequest request, UserPrincipal actor);

    CourseDetailResponse cloneCourse(UUID courseId, CloneCourseRequest request, UserPrincipal actor);

    void deleteCourse(UUID courseId, UserPrincipal actor);

    CourseChapterResponse addChapter(UUID courseId, SaveChapterRequest request, UserPrincipal actor);

    CourseChapterResponse updateChapter(UUID courseId, UUID chapterId, SaveChapterRequest request, UserPrincipal actor);

    List<CourseChapterResponse> reorderChapters(UUID courseId, ReorderIdsRequest request, UserPrincipal actor);

    void deleteChapter(UUID courseId, UUID chapterId, UserPrincipal actor);

    LessonDetailResponse createLesson(UUID courseId, UUID chapterId, SaveLessonRequest request, UserPrincipal actor);

    List<CourseDetailResponse.LessonSummaryInTreeResponse> reorderLessons(
            UUID courseId,
            UUID chapterId,
            ReorderIdsRequest request,
            UserPrincipal actor
    );

    LessonDetailResponse getLessonById(UUID lessonId, UserPrincipal actor);

    LessonDetailResponse updateLesson(UUID lessonId, SaveLessonRequest request, UserPrincipal actor);

    LessonDetailResponse updateLessonStatus(UUID lessonId, UpdateLessonStatusRequest request, UserPrincipal actor);

    void deleteLesson(UUID lessonId, UserPrincipal actor);

    LessonItemResponse addLessonItem(UUID lessonId, SaveLessonItemRequest request, UserPrincipal actor);

    LessonItemResponse updateLessonItem(UUID lessonId, UUID itemId, SaveLessonItemRequest request, UserPrincipal actor);

    List<LessonItemResponse> reorderLessonItems(UUID lessonId, ReorderIdsRequest request, UserPrincipal actor);

    void deleteLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor);
}
