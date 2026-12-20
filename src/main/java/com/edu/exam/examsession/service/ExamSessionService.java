package com.edu.exam.examsession.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.examsession.dto.AssignExamSessionUsersRequest;
import com.edu.exam.examsession.dto.CreateExamSessionRequest;
import com.edu.exam.examsession.dto.ExamSessionAssigneeResponse;
import com.edu.exam.examsession.dto.ExamSessionEligibilityResponse;
import com.edu.exam.examsession.dto.ExamSessionResponse;
import com.edu.exam.examsession.dto.UpdateExamSessionRequest;
import com.edu.exam.examsession.dto.UpdateExamSessionStatusRequest;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.security.UserPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface ExamSessionService {

    ExamSessionResponse createSession(CreateExamSessionRequest request, UserPrincipal actor);

    PageResponse<ExamSessionResponse> searchSessions(
            String keyword,
            ExamSessionScopeType scopeType,
            UUID classroomId,
            UUID courseId,
            UUID lessonId,
            UUID examId,
            ExamSessionStatus status,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    ExamSessionResponse getSessionById(UUID id, UserPrincipal actor);

    ExamSessionResponse getSessionByNumericId(Long numericId, UserPrincipal actor);

    ExamSessionResponse updateSession(UUID id, UpdateExamSessionRequest request, UserPrincipal actor);

    ExamSessionResponse updateSessionStatus(UUID id, UpdateExamSessionStatusRequest request, UserPrincipal actor);

    void deleteSession(UUID id, UserPrincipal actor);

    List<ExamSessionAssigneeResponse> assignUsers(UUID id, AssignExamSessionUsersRequest request, UserPrincipal actor);

    void unassignUser(UUID id, UUID userId, UserPrincipal actor);

    ExamSessionEligibilityResponse checkEligibility(UUID id, UserPrincipal actor);
}
