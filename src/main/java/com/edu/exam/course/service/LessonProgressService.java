package com.edu.exam.course.service;

import com.edu.exam.course.dto.CourseProgressOverviewResponse;
import com.edu.exam.course.dto.LessonProgressResponse;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonProgress;
import com.edu.exam.security.UserPrincipal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Hợp đồng nghiệp vụ kiểm tra khóa bài học, cập nhật tiến độ học tập và tổng hợp tiến độ lớp học.
 */
public interface LessonProgressService {

    record LockEvaluation(boolean locked, String reason) {
        public static final LockEvaluation UNLOCKED = new LockEvaluation(false, null);
    }

    LockEvaluation evaluateLock(
            Lesson lesson,
            Map<UUID, LessonProgress> progressByLessonId,
            Instant now
    );

    LessonProgressResponse completeLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor);

    LessonProgressResponse uncompleteLessonItem(UUID lessonId, UUID itemId, UserPrincipal actor);

    CourseProgressOverviewResponse getCourseProgressOverview(UUID courseId, UserPrincipal actor);
}
