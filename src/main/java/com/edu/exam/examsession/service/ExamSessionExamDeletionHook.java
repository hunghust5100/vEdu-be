package com.edu.exam.examsession.service;

import com.edu.exam.exam.service.ExamDeletionHook;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa mềm {@code Exam} nếu đang được dùng trong kỳ thi đã {@code PUBLISHED} hoặc {@code CLOSED}.
 */
@Component
@RequiredArgsConstructor
public class ExamSessionExamDeletionHook implements ExamDeletionHook {

    private final ExamSessionRepository examSessionRepository;

    @Override
    public void assertCanDeleteExam(UUID examId) {
        if (examSessionRepository.existsByExamIdAndStatusIn(
                examId, List.of(ExamSessionStatus.PUBLISHED, ExamSessionStatus.CLOSED)
        )) {
            throw new AppException(
                    ErrorCode.EXAM_IN_USE,
                    "Exam is currently used in one or more published/closed exam sessions"
            );
        }
    }

    @Override
    public void onExamDeleted(UUID examId) {
        // Đã chặn xóa nếu còn kỳ thi PUBLISHED/CLOSED.
    }
}
