package com.edu.exam.grading.service;

import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.grading.dto.GradeAnswerRequest;
import com.edu.exam.grading.dto.GradingAdjustmentResponse;
import com.edu.exam.grading.dto.GradingAttemptDetailResponse;
import com.edu.exam.grading.dto.GradingQueueItemResponse;
import com.edu.exam.grading.dto.QuestionGradingEntryResponse;
import com.edu.exam.security.UserPrincipal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface GradingService {

    PageResponse<GradingQueueItemResponse> listGradingQueue(
            UUID examSessionId,
            UUID classroomId,
            AttemptStatus status,
            Pageable pageable,
            UserPrincipal actor
    );

    GradingAttemptDetailResponse getAttemptForGrading(UUID attemptId, UserPrincipal actor);

    List<QuestionGradingEntryResponse> listQuestionResponsesForGrading(
            UUID sessionId,
            UUID questionId,
            boolean anonymous,
            UserPrincipal actor
    );

    GradingAttemptDetailResponse gradeAnswer(
            UUID attemptId,
            UUID answerId,
            GradeAnswerRequest request,
            UserPrincipal actor
    );

    GradingAttemptDetailResponse regradeAttempt(UUID attemptId, boolean overrideManual, UserPrincipal actor);

    Map<String, Integer> publishSessionGrades(UUID sessionId, UserPrincipal actor);

    List<GradingAdjustmentResponse> listAdjustments(UUID attemptId, UserPrincipal actor);
}
