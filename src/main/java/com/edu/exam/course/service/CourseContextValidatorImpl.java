package com.edu.exam.course.service;

import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.entity.LessonStatus;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.course.repository.LessonRepository;
import com.edu.exam.examsession.service.CourseContextValidator;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Triển khai {@link CourseContextValidator} cho {@code examsession} mà không tạo phụ thuộc vòng.
 */
@Component
@RequiredArgsConstructor
public class CourseContextValidatorImpl implements CourseContextValidator {

    private final CourseRepository courseRepository;
    private final LessonRepository lessonRepository;

    @Override
    public void validateCourseBelongsToClassroom(UUID courseId, UUID classroomId) {
        var course = courseRepository.findByIdAndStatusNot(courseId, CourseStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        if (!course.getClassroomId().equals(classroomId)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Course does not belong to the specified classroom");
        }
    }

    @Override
    public void validateLessonBelongsToCourse(UUID lessonId, UUID courseId) {
        lessonRepository.findByIdAndCourseIdAndStatusNot(lessonId, courseId, LessonStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "Lesson does not belong to the specified course"
                ));
    }
}
