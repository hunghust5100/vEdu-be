package com.edu.exam.attempt.service;

import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;

/**
 * Hook thông báo khi học sinh nộp bài thành công (ví dụ {@code course} tự động cập nhật {@code LessonProgress}).
 */
public interface AttemptCompletionHook {

    void onAttemptSubmitted(
            UserPrincipal actor,
            AttemptMode mode,
            UUID examId,
            UUID examSessionId,
            UUID lessonId
    );
}
