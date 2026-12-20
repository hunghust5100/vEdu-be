package com.edu.exam.course.service;

import com.edu.exam.course.repository.LessonItemRepository;
import com.edu.exam.exam.service.ExamDeletionHook;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code Exam} nếu đề thi đang được gắn trong mục {@code PRACTICE_EXAM} của khóa học chưa xóa.
 */
@Component
@RequiredArgsConstructor
public class CourseExamDeletionHook implements ExamDeletionHook {

    private final LessonItemRepository lessonItemRepository;

    @Override
    public void assertCanDeleteExam(UUID examId) {
        if (lessonItemRepository.existsActiveReferenceToExam(examId)) {
            throw new AppException(
                    ErrorCode.EXAM_IN_USE,
                    "Exam is currently attached to one or more course lessons"
            );
        }
    }

    @Override
    public void onExamDeleted(UUID examId) {
        // Không cần xử lý thêm vì đã chặn xóa khi còn liên kết trong bài học.
    }
}
