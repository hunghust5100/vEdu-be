package com.edu.exam.attempt.dto;

import com.edu.exam.attempt.model.StudentResponse;
import java.util.List;
import java.util.UUID;

public record CheckPracticeAnswerRequest(
        StudentResponse response,
        List<UUID> attachmentFileIds
) {
}
