package com.edu.exam.classroom.dto;

import java.util.UUID;

public record JoinCodeResponse(
        UUID classroomId,
        String joinCode,
        boolean joinCodeEnabled
) {
}
