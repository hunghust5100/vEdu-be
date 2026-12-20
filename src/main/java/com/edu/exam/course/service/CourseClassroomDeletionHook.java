package com.edu.exam.course.service;

import com.edu.exam.classroom.service.ClassroomDeletionHook;
import com.edu.exam.course.entity.CourseStatus;
import com.edu.exam.course.repository.CourseRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code Classroom} nếu vẫn còn {@code Course} chưa xóa.
 */
@Component
@RequiredArgsConstructor
public class CourseClassroomDeletionHook implements ClassroomDeletionHook {

    private final CourseRepository courseRepository;

    @Override
    public void assertCanDeleteClassroom(UUID classroomId) {
        if (courseRepository.existsByClassroomIdAndStatusNot(classroomId, CourseStatus.DELETED)) {
            throw new AppException(
                    ErrorCode.CLASSROOM_IN_USE,
                    "Cannot delete classroom that still has active courses"
            );
        }
    }

    @Override
    public void onClassroomDeleted(UUID classroomId) {
        // Không cần xử lý thêm vì đã chặn xóa khi còn khóa học.
    }
}
