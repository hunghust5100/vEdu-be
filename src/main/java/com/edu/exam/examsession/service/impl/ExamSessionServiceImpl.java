package com.edu.exam.examsession.service.impl;

import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.examsession.dto.AssignExamSessionUsersRequest;
import com.edu.exam.examsession.dto.AssignExamSessionUsersRequest.AssigneeEntry;
import com.edu.exam.examsession.dto.CreateExamSessionRequest;
import com.edu.exam.examsession.dto.ExamSessionAssigneeResponse;
import com.edu.exam.examsession.dto.ExamSessionEligibilityResponse;
import com.edu.exam.examsession.dto.ExamSessionResponse;
import com.edu.exam.examsession.dto.UpdateExamSessionRequest;
import com.edu.exam.examsession.dto.UpdateExamSessionStatusRequest;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionAssignee;
import com.edu.exam.examsession.entity.ExamSessionScopeType;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import com.edu.exam.examsession.repository.ExamSessionAssigneeRepository;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.examsession.repository.ExamSessionSpecification;
import com.edu.exam.examsession.service.CourseContextValidator;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.examsession.service.ExamSessionAttemptStatsProvider;
import com.edu.exam.examsession.service.ExamSessionDeletionHook;
import com.edu.exam.examsession.service.ExamSessionService;
import com.edu.exam.examsession.service.ExamSnapshotBuilder;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ Tổ chức thi / Giao bài kiểm tra ({@link ExamSession}) và chốt {@link ExamSnapshot}.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamSessionServiceImpl implements ExamSessionService, ExamSessionAccessProvider {

    private final ExamSessionRepository sessionRepository;
    private final ExamSessionAssigneeRepository assigneeRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final ClassroomMembershipProvider classroomMembershipProvider;
    private final ObjectProvider<CourseContextValidator> courseContextValidatorProvider;
    private final ObjectProvider<ExamSessionAttemptStatsProvider> attemptStatsProvider;
    private final List<ExamSessionDeletionHook> deletionHooks;
    private final ExamSnapshotBuilder snapshotBuilder;
    private final NumericIdGenerator numericIdGenerator;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public ExamSessionResponse createSession(CreateExamSessionRequest request, UserPrincipal actor) {
        Exam exam = examRepository.findByIdAndStatusNot(request.examId(), ExamStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_NOT_FOUND));
        if (!isAdmin(actor) && !exam.getOwnerId().equals(actor.getId())
                && exam.getVisibility() != ContentVisibility.PUBLIC) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to organize this private exam");
        }
        if (exam.getStatus() == ExamStatus.ARCHIVED) {
            throw new AppException(ErrorCode.EXAM_INVALID_STATE, "Cannot create session from an archived exam");
        }

        validateWindow(request.openAt(), request.closeAt());
        validateScopeAndPermissions(request.scopeType(), request.classroomId(), request.courseId(), request.lessonId(), actor);

        String passwordHash = (request.accessPassword() != null && !request.accessPassword().isBlank())
                ? passwordEncoder.encode(request.accessPassword().trim())
                : null;

        ExamSession session = ExamSession.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM_SESSION))
                .examId(exam.getId())
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .scopeType(request.scopeType())
                .classroomId(request.classroomId())
                .courseId(request.courseId())
                .lessonId(request.lessonId())
                .openAt(request.openAt())
                .closeAt(request.closeAt())
                .durationMinutes(request.durationMinutes())
                .lateGraceSeconds(request.lateGraceSeconds() != null ? request.lateGraceSeconds() : 30)
                .maxAttempts(request.maxAttempts() != null ? request.maxAttempts() : 1)
                .scoreAggregation(request.scoreAggregation() != null ? request.scoreAggregation() : ScoreAggregationPolicy.HIGHEST)
                .shuffleQuestions(Boolean.TRUE.equals(request.shuffleQuestions()))
                .shuffleOptions(Boolean.TRUE.equals(request.shuffleOptions()))
                .accessPasswordHash(passwordHash)
                .resultVisibilityPolicy(request.resultVisibilityPolicy() != null
                        ? request.resultVisibilityPolicy()
                        : ResultVisibilityPolicy.defaultPolicy())
                .gradingPolicy(request.gradingPolicy() != null
                        ? request.gradingPolicy()
                        : GradingPolicy.defaultPolicy())
                .status(ExamSessionStatus.DRAFT)
                .ownerId(actor.getId())
                .build();

        return toResponse(sessionRepository.save(session));
    }

    @Override
    public PageResponse<ExamSessionResponse> searchSessions(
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
    ) {
        boolean isTeacherOrAdmin = isAdmin(actor) || actor.getRole() == UserRole.TEACHER;
        List<UUID> studentClassrooms = List.of();
        List<UUID> assignedSessions = List.of();
        UUID effectiveOwnerId = ownerId;

        if (!isTeacherOrAdmin) {
            studentClassrooms = classroomMembershipProvider.findActiveClassroomIdsByUser(actor.getId());
            assignedSessions = assigneeRepository.findByUserId(actor.getId()).stream()
                    .map(ExamSessionAssignee::getExamSessionId)
                    .toList();
        } else if (!isAdmin(actor) && classroomId == null && ownerId == null) {
            effectiveOwnerId = actor.getId();
        } else if (!isAdmin(actor) && classroomId != null
                && !classroomMembershipProvider.isTeacherOrOwner(classroomId, actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have access to this classroom's sessions");
        }

        Specification<ExamSession> spec = ExamSessionSpecification.filter(
                keyword, scopeType, classroomId, courseId, lessonId, examId, status, effectiveOwnerId,
                !isTeacherOrAdmin, studentClassrooms, assignedSessions
        );
        Page<ExamSession> page = sessionRepository.findAll(spec, pageable);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Override
    public ExamSessionResponse getSessionById(UUID id, UserPrincipal actor) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanRead(session, actor);
        return toResponse(session);
    }

    @Override
    public ExamSessionResponse getSessionByNumericId(Long numericId, UserPrincipal actor) {
        ExamSession session = sessionRepository.findByNumericIdAndStatusNot(numericId, ExamSessionStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_SESSION_NOT_FOUND));
        assertCanRead(session, actor);
        return toResponse(session);
    }

    @Override
    @Transactional
    public ExamSessionResponse updateSession(UUID id, UpdateExamSessionRequest request, UserPrincipal actor) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanManage(session, actor);

        ExamSessionScopeType targetScope = request.scopeType() != null ? request.scopeType() : session.getScopeType();
        UUID targetClassroomId = request.scopeType() != null ? request.classroomId() : session.getClassroomId();
        UUID targetCourseId = request.scopeType() != null ? request.courseId() : session.getCourseId();
        UUID targetLessonId = request.scopeType() != null ? request.lessonId() : session.getLessonId();
        if (request.scopeType() != null) {
            validateScopeAndPermissions(targetScope, targetClassroomId, targetCourseId, targetLessonId, actor);
        }

        Instant newOpenAt = request.openAt() != null ? request.openAt() : session.getOpenAt();
        Instant newCloseAt = request.closeAt() != null ? request.closeAt() : session.getCloseAt();
        validateWindow(newOpenAt, newCloseAt);

        long totalAttempts = countTotalAttempts(id);
        if (totalAttempts > 0 && request.gradingPolicy() != null) {
            throw new AppException(
                    ErrorCode.EXAM_SESSION_INVALID_STATE,
                    "Cannot change gradingPolicy after attempts have already been started"
            );
        }

        session.setTitle(request.title().trim());
        session.setDescription(trimToNull(request.description()));
        session.setScopeType(targetScope);
        session.setClassroomId(targetClassroomId);
        session.setCourseId(targetCourseId);
        session.setLessonId(targetLessonId);
        session.setOpenAt(newOpenAt);
        session.setCloseAt(newCloseAt);
        if (request.durationMinutes() != null) {
            session.setDurationMinutes(request.durationMinutes());
        }
        if (request.lateGraceSeconds() != null) {
            session.setLateGraceSeconds(request.lateGraceSeconds());
        }
        if (request.maxAttempts() != null) {
            session.setMaxAttempts(request.maxAttempts());
        }
        if (request.scoreAggregation() != null) {
            session.setScoreAggregation(request.scoreAggregation());
        }
        if (request.shuffleQuestions() != null) {
            session.setShuffleQuestions(request.shuffleQuestions());
        }
        if (request.shuffleOptions() != null) {
            session.setShuffleOptions(request.shuffleOptions());
        }
        if (Boolean.TRUE.equals(request.clearPassword())) {
            session.setAccessPasswordHash(null);
        } else if (request.accessPassword() != null && !request.accessPassword().isBlank()) {
            session.setAccessPasswordHash(passwordEncoder.encode(request.accessPassword().trim()));
        }
        if (request.resultVisibilityPolicy() != null) {
            session.setResultVisibilityPolicy(request.resultVisibilityPolicy());
        }
        if (request.gradingPolicy() != null) {
            session.setGradingPolicy(request.gradingPolicy());
        }

        return toResponse(sessionRepository.save(session));
    }

    @Override
    @Transactional
    public ExamSessionResponse updateSessionStatus(
            UUID id,
            UpdateExamSessionStatusRequest request,
            UserPrincipal actor
    ) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanManage(session, actor);

        ExamSessionStatus target = request.status();
        if (target == ExamSessionStatus.DELETED) {
            throw new AppException(ErrorCode.EXAM_SESSION_INVALID_STATE, "Use DELETE endpoint to delete an exam session");
        }

        if (target == ExamSessionStatus.PUBLISHED && session.getExamSnapshot() == null) {
            Exam exam = examRepository.findByIdAndStatusNot(session.getExamId(), ExamStatus.DELETED)
                    .orElseThrow(() -> new AppException(ErrorCode.EXAM_NOT_FOUND));
            ExamSnapshot snapshot = snapshotBuilder.buildSnapshot(exam);
            session.setExamSnapshot(snapshot);
        }

        session.setStatus(target);
        return toResponse(sessionRepository.save(session));
    }

    @Override
    @Transactional
    public void deleteSession(UUID id, UserPrincipal actor) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanManage(session, actor);

        for (ExamSessionDeletionHook hook : deletionHooks) {
            hook.assertCanDeleteExamSession(id);
        }

        session.setStatus(ExamSessionStatus.DELETED);
        session.setDeletedAt(Instant.now());
        sessionRepository.save(session);

        for (ExamSessionDeletionHook hook : deletionHooks) {
            hook.onExamSessionDeleted(id);
        }
    }

    @Override
    @Transactional
    public List<ExamSessionAssigneeResponse> assignUsers(
            UUID id,
            AssignExamSessionUsersRequest request,
            UserPrincipal actor
    ) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanManage(session, actor);

        Set<UUID> userIds = request.assignees().stream()
                .map(AssigneeEntry::userId)
                .collect(Collectors.toSet());
        Map<UUID, User> usersById = userRepository.findAllById(userIds).stream()
                .filter(u -> u.getStatus() != UserStatus.DELETED)
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Instant now = Instant.now();
        List<ExamSessionAssignee> savedList = new ArrayList<>();
        for (AssigneeEntry entry : request.assignees()) {
            if (!usersById.containsKey(entry.userId())) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "User not found: " + entry.userId());
            }
            ExamSessionAssignee assignee = assigneeRepository
                    .findByExamSessionIdAndUserId(id, entry.userId())
                    .orElseGet(() -> ExamSessionAssignee.builder()
                            .examSessionId(id)
                            .userId(entry.userId())
                            .assignedAt(now)
                            .build());
            assignee.setExtraTimeMinutes(entry.extraTimeMinutes() != null ? entry.extraTimeMinutes() : 0);
            assignee.setExtraAttempts(entry.extraAttempts() != null ? entry.extraAttempts() : 0);
            savedList.add(assigneeRepository.save(assignee));
        }

        return savedList.stream()
                .map(a -> {
                    User u = usersById.get(a.getUserId());
                    return new ExamSessionAssigneeResponse(
                            a.getId(), a.getExamSessionId(), a.getUserId(),
                            u != null ? u.getUsername() : null,
                            u != null ? u.getFullName() : null,
                            u != null ? u.getEmail() : null,
                            a.getExtraTimeMinutes(), a.getExtraAttempts(), a.getAssignedAt()
                    );
                })
                .toList();
    }

    @Override
    @Transactional
    public void unassignUser(UUID id, UUID userId, UserPrincipal actor) {
        ExamSession session = requireNonDeletedSession(id);
        assertCanManage(session, actor);
        assigneeRepository.deleteByExamSessionIdAndUserId(id, userId);
    }

    @Override
    public ExamSessionEligibilityResponse checkEligibility(UUID id, UserPrincipal actor) {
        ExamSession session = requireNonDeletedSession(id);
        boolean passwordRequired = session.getAccessPasswordHash() != null;
        Optional<ExamSessionAssignee> assigneeOpt = assigneeRepository.findByExamSessionIdAndUserId(id, actor.getId());
        int extraTime = assigneeOpt.map(ExamSessionAssignee::getExtraTimeMinutes).orElse(0);
        int extraAttempts = assigneeOpt.map(ExamSessionAssignee::getExtraAttempts).orElse(0);
        int maxAllowed = session.getMaxAttempts() == 0 ? 0 : session.getMaxAttempts() + extraAttempts;
        int effectiveDuration = session.getDurationMinutes() + extraTime;

        ExamSessionAttemptStatsProvider stats = attemptStatsProvider.getIfAvailable();
        int usedAttempts = stats != null ? (int) stats.countStudentAttempts(id, actor.getId()) : 0;
        UUID resumableId = stats != null ? stats.findInProgressAttemptId(id, actor.getId()) : null;
        Integer remaining = maxAllowed == 0 ? null : Math.max(0, maxAllowed - usedAttempts);

        if (!isManager(session, actor) && !canStudentAccessSession(session, actor.getId())) {
            return new ExamSessionEligibilityResponse(
                    id, false, "You are not eligible for this exam session", passwordRequired,
                    usedAttempts, maxAllowed, remaining, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), null
            );
        }
        if (resumableId != null) {
            return new ExamSessionEligibilityResponse(
                    id, true, "You have an in-progress attempt that can be resumed", passwordRequired,
                    usedAttempts, maxAllowed, remaining, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), resumableId
            );
        }
        if (session.getStatus() != ExamSessionStatus.PUBLISHED) {
            return new ExamSessionEligibilityResponse(
                    id, false, "Exam session is not published", passwordRequired,
                    usedAttempts, maxAllowed, remaining, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), null
            );
        }
        Instant now = Instant.now();
        if (session.getOpenAt() != null && now.isBefore(session.getOpenAt())) {
            return new ExamSessionEligibilityResponse(
                    id, false, "Exam session has not opened yet", passwordRequired,
                    usedAttempts, maxAllowed, remaining, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), null
            );
        }
        if (session.getCloseAt() != null && now.isAfter(session.getCloseAt())) {
            return new ExamSessionEligibilityResponse(
                    id, false, "Exam session has closed", passwordRequired,
                    usedAttempts, maxAllowed, remaining, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), null
            );
        }
        if (maxAllowed > 0 && usedAttempts >= maxAllowed) {
            return new ExamSessionEligibilityResponse(
                    id, false, "Maximum number of attempts reached", passwordRequired,
                    usedAttempts, maxAllowed, 0, effectiveDuration,
                    session.getOpenAt(), session.getCloseAt(), null
            );
        }
        return new ExamSessionEligibilityResponse(
                id, true, null, passwordRequired,
                usedAttempts, maxAllowed, remaining, effectiveDuration,
                session.getOpenAt(), session.getCloseAt(), null
        );
    }

    // ---- ExamSessionAccessProvider ----

    @Override
    public ExamSession requireNonDeletedSession(UUID sessionId) {
        return sessionRepository.findByIdAndStatusNot(sessionId, ExamSessionStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_SESSION_NOT_FOUND));
    }

    @Override
    public boolean canStudentAccessSession(ExamSession session, UUID userId) {
        if (session.getStatus() != ExamSessionStatus.PUBLISHED && session.getStatus() != ExamSessionStatus.CLOSED) {
            return false;
        }
        if (assigneeRepository.existsByExamSessionIdAndUserId(session.getId(), userId)) {
            return true;
        }
        return switch (session.getScopeType()) {
            case PUBLIC -> true;
            case CLASSROOM, COURSE, LESSON -> session.getClassroomId() != null
                    && classroomMembershipProvider.isActiveMember(session.getClassroomId(), userId);
            case ASSIGNED_USERS -> false;
        };
    }

    @Override
    public boolean isManager(ExamSession session, UserPrincipal actor) {
        if (isAdmin(actor) || session.getOwnerId().equals(actor.getId())) {
            return true;
        }
        return session.getClassroomId() != null
                && classroomMembershipProvider.isTeacherOrOwner(session.getClassroomId(), actor.getId());
    }

    @Override
    public Optional<ExamSessionAssignee> findAssignee(UUID sessionId, UUID userId) {
        return assigneeRepository.findByExamSessionIdAndUserId(sessionId, userId);
    }

    @Override
    public Map<UUID, ExamSessionBrief> findBriefsByIds(Collection<UUID> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Map.of();
        }
        return sessionRepository.findAllByIdInAndStatusNot(sessionIds, ExamSessionStatus.DELETED).stream()
                .collect(Collectors.toMap(
                        ExamSession::getId,
                        s -> new ExamSessionBrief(
                                s.getId(), s.getNumericId(), s.getExamId(), s.getTitle(),
                                s.getClassroomId(), s.getOpenAt(), s.getCloseAt(),
                                s.getDurationMinutes(), s.getMaxAttempts(), s.getStatus()
                        )
                ));
    }

    @Override
    public List<ExamSession> findSessionsByClassroom(UUID classroomId) {
        return sessionRepository.findByClassroomIdAndStatusNotOrderByCreatedAtDesc(
                classroomId, ExamSessionStatus.DELETED
        );
    }

    @Override
    public boolean verifyPasswordIfRequired(ExamSession session, String rawPassword) {
        if (session.getAccessPasswordHash() == null) {
            return true;
        }
        return rawPassword != null && passwordEncoder.matches(rawPassword.trim(), session.getAccessPasswordHash());
    }

    // ---- Helpers ----

    private void validateWindow(Instant openAt, Instant closeAt) {
        if (openAt != null && closeAt != null && !closeAt.isAfter(openAt)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "closeAt must be after openAt");
        }
    }

    private void validateScopeAndPermissions(
            ExamSessionScopeType scopeType,
            UUID classroomId,
            UUID courseId,
            UUID lessonId,
            UserPrincipal actor
    ) {
        CourseContextValidator validator = courseContextValidatorProvider.getIfAvailable();
        switch (scopeType) {
            case PUBLIC, ASSIGNED_USERS -> {
                if (classroomId != null && !isAdmin(actor)
                        && !classroomMembershipProvider.isTeacherOrOwner(classroomId, actor.getId())) {
                    throw new AppException(ErrorCode.FORBIDDEN, "You cannot manage the specified classroom");
                }
            }
            case CLASSROOM -> {
                if (classroomId == null) {
                    throw new AppException(ErrorCode.INVALID_REQUEST, "classroomId is required for CLASSROOM scope");
                }
                assertCanManageClassroom(classroomId, actor);
            }
            case COURSE -> {
                if (classroomId == null || courseId == null) {
                    throw new AppException(ErrorCode.INVALID_REQUEST, "classroomId and courseId are required for COURSE scope");
                }
                assertCanManageClassroom(classroomId, actor);
                if (validator != null) {
                    validator.validateCourseBelongsToClassroom(courseId, classroomId);
                }
            }
            case LESSON -> {
                if (classroomId == null || courseId == null || lessonId == null) {
                    throw new AppException(ErrorCode.INVALID_REQUEST, "classroomId, courseId, and lessonId are required for LESSON scope");
                }
                assertCanManageClassroom(classroomId, actor);
                if (validator != null) {
                    validator.validateCourseBelongsToClassroom(courseId, classroomId);
                    validator.validateLessonBelongsToCourse(lessonId, courseId);
                }
            }
        }
    }

    private void assertCanManageClassroom(UUID classroomId, UserPrincipal actor) {
        if (!isAdmin(actor) && !classroomMembershipProvider.isTeacherOrOwner(classroomId, actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to organize exams in this classroom");
        }
    }

    private void assertCanRead(ExamSession session, UserPrincipal actor) {
        if (isManager(session, actor) || canStudentAccessSession(session, actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have access to this exam session");
    }

    private void assertCanManage(ExamSession session, UserPrincipal actor) {
        if (!isManager(session, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to manage this exam session");
        }
    }

    private long countTotalAttempts(UUID sessionId) {
        ExamSessionAttemptStatsProvider stats = attemptStatsProvider.getIfAvailable();
        return stats != null ? stats.countTotalAttempts(sessionId) : 0L;
    }

    private ExamSessionResponse toResponse(ExamSession s) {
        ExamSnapshot snap = s.getExamSnapshot();
        return new ExamSessionResponse(
                s.getId(),
                s.getNumericId(),
                s.getExamId(),
                s.getTitle(),
                s.getDescription(),
                s.getScopeType(),
                s.getClassroomId(),
                s.getCourseId(),
                s.getLessonId(),
                s.getOpenAt(),
                s.getCloseAt(),
                s.getDurationMinutes(),
                s.getLateGraceSeconds(),
                s.getMaxAttempts(),
                s.getScoreAggregation(),
                s.isShuffleQuestions(),
                s.isShuffleOptions(),
                s.getAccessPasswordHash() != null,
                s.getResultVisibilityPolicy(),
                s.getGradingPolicy(),
                snap != null,
                snap != null ? snap.totalQuestions() : 0,
                snap != null ? snap.totalPoints() : null,
                s.getStatus(),
                s.getOwnerId(),
                s.getVersion(),
                s.getCreatedAt(),
                s.getUpdatedAt()
        );
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
