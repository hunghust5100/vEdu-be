package com.edu.exam.course.service;

import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.examsession.service.ExamSessionDeletionHook;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code ExamSession} nếu đang được gắn trong bài học chưa xóa.
 */
@Component
@RequiredArgsConstructor
public class CourseExamSessionDeletionHook implements ExamSessionDeletionHook {

    private final LessonItemRepository lessonItemRepository;

    @Override
    public void assertCanDeleteExamSession(UUID examSessionId) {
        if (lessonItemRepository.existsActiveReferenceToExamSession(examSessionId)) {
            throw new AppException(
                    ErrorCode.EXAM_SESSION_IN_USE,
                    "Exam session is currently attached to one or more course lessons"
            );
        }
    }

    @Override
    public void onExamSessionDeleted(UUID examSessionId) {
        // Đã chặn xóa khi còn liên kết trong bài học.
    }
}
