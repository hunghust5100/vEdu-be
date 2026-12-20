package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.model.PracticeAttemptConfig;
import java.util.UUID;

public record StartPracticeAttemptRequest(
        UUID classroomId,
        UUID courseId,
        UUID lessonId,
        PracticeAttemptConfig config
) {
}
