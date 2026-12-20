package com.edu.exam.course.service;

import com.edu.exam.attempt.service.PracticeExamAccessHook;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.course.entity.Course;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.Lesson;
import com.edu.exam.course.entity.LessonItemType;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.course.repository.LessonRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Cho phép học sinh luyện tập đề {@code PRIVATE + PUBLISHED} nếu đề đó đang được gắn trong bài học
 * {@code PUBLISHED} thuộc khóa học {@code PUBLISHED} của lớp học mà học sinh là thành viên {@code ACTIVE}.
 */
@Component
@RequiredArgsConstructor
public class CoursePracticeExamAccessHook implements PracticeExamAccessHook {

    private final LessonRepository lessonRepository;
    private final CourseRepository courseRepository;
    private final LessonItemRepository lessonItemRepository;
    private final ClassroomMembershipProvider classroomMembershipProvider;

    @Override
    public boolean canStudentPracticeExam(UUID examId, UUID studentId, UUID lessonId) {
        if (lessonId != null) {
            return canAccessInLesson(examId, studentId, lessonId);
        }
        List<UUID> classroomIds = classroomMembershipProvider.findActiveClassroomIdsByUser(studentId);
        if (classroomIds.isEmpty()) {
            return false;
        }
        for (UUID classroomId : classroomIds) {
            List<Course> publishedCourses = courseRepository.findByClassroomIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                    classroomId, List.of(CourseStatus.PUBLISHED)
            );
            for (Course course : publishedCourses) {
                List<Lesson> publishedLessons = lessonRepository.findByCourseIdAndStatusInOrderByOrderIndexAscCreatedAtAsc(
                        course.getId(), List.of(LessonStatus.PUBLISHED)
                );
                for (Lesson lesson : publishedLessons) {
                    boolean attached = lessonItemRepository
                            .findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lesson.getId())
                            .stream()
                            .anyMatch(item -> item.getItemType() == LessonItemType.PRACTICE_EXAM
                                    && examId.equals(item.getExamId()));
                    if (attached) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean canAccessInLesson(UUID examId, UUID studentId, UUID lessonId) {
        Lesson lesson = lessonRepository.findByIdAndStatusNot(lessonId, LessonStatus.DELETED).orElse(null);
        if (lesson == null || lesson.getStatus() != LessonStatus.PUBLISHED) {
            return false;
        }
        Course course = courseRepository.findByIdAndStatusNot(lesson.getCourseId(), CourseStatus.DELETED).orElse(null);
        if (course == null || course.getStatus() != CourseStatus.PUBLISHED) {
            return false;
        }
        if (!classroomMembershipProvider.isActiveMember(course.getClassroomId(), studentId)) {
            return false;
        }
        return lessonItemRepository.findByLessonIdAndDeletedAtIsNullOrderByOrderIndexAscCreatedAtAsc(lessonId).stream()
                .anyMatch(item -> item.getItemType() == LessonItemType.PRACTICE_EXAM
                        && examId.equals(item.getExamId()));
    }
}
