package com.edu.exam.attempt.service;

import com.edu.exam.attempt.dto.AttemptPaperResponse;
import com.edu.exam.attempt.dto.AttemptResultResponse;
import com.edu.exam.attempt.dto.AttemptSummaryResponse;
import com.edu.exam.attempt.dto.CheckPracticeAnswerRequest;
import com.edu.exam.attempt.dto.CheckPracticeAnswerResponse;
import com.edu.exam.attempt.dto.LogAttemptEventRequest;
import com.edu.exam.attempt.dto.SaveAttemptAnswersRequest;
import com.edu.exam.attempt.dto.StartPracticeAttemptRequest;
import com.edu.exam.attempt.dto.StartSessionAttemptRequest;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AttemptService {

    AttemptPaperResponse startSessionAttempt(UUID sessionId, StartSessionAttemptRequest request, UserPrincipal actor);

    AttemptPaperResponse startPracticeAttempt(UUID examId, StartPracticeAttemptRequest request, UserPrincipal actor);

    PageResponse<AttemptSummaryResponse> listMyAttempts(
            AttemptMode mode,
            UUID examId,
            UUID examSessionId,
            AttemptStatus status,
            Pageable pageable,
            UserPrincipal actor
    );

    AttemptPaperResponse getAttemptPaper(UUID attemptId, UserPrincipal actor);

    AttemptPaperResponse saveAnswers(UUID attemptId, SaveAttemptAnswersRequest request, UserPrincipal actor);

    CheckPracticeAnswerResponse checkPracticeAnswer(
            UUID attemptId,
            UUID questionId,
            CheckPracticeAnswerRequest request,
            UserPrincipal actor
    );

    void logEvent(UUID attemptId, LogAttemptEventRequest request, UserPrincipal actor);

    AttemptResultResponse submitAttempt(UUID attemptId, UserPrincipal actor);

    AttemptResultResponse getAttemptResult(UUID attemptId, UserPrincipal actor);

    int autoSubmitExpiredAttempts(int batchSize);
}
