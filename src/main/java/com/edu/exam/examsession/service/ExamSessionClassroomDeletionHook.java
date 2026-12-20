package com.edu.exam.examsession.service;

import com.edu.exam.classroom.service.ClassroomDeletionHook;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code Classroom} nếu vẫn còn kỳ thi đang mở ({@code PUBLISHED}).
 */
@Component
@RequiredArgsConstructor
public class ExamSessionClassroomDeletionHook implements ClassroomDeletionHook {

    private final ExamSessionRepository examSessionRepository;

    @Override
    public void assertCanDeleteClassroom(UUID classroomId) {
        if (examSessionRepository.existsByClassroomIdAndStatus(classroomId, ExamSessionStatus.PUBLISHED)) {
            throw new AppException(
                    ErrorCode.CLASSROOM_IN_USE,
                    "Cannot delete classroom that still has published exam sessions"
            );
        }
    }

    @Override
    public void onClassroomDeleted(UUID classroomId) {
        // Đã chặn xóa khi còn kỳ thi PUBLISHED.
    }
}
