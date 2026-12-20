package com.edu.exam.grading.service.impl;

import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.model.RubricScoreItem;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptAutoGrader;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.repository.ExamSessionRepository;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.examsession.service.ExamSessionAccessProvider.ExamSessionBrief;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.grading.dto.GradeAnswerRequest;
import com.edu.exam.grading.dto.GradingAdjustmentResponse;
import com.edu.exam.grading.dto.GradingAttemptDetailResponse;
import com.edu.exam.grading.dto.GradingAttemptDetailResponse.GradingAnswerItem;
import com.edu.exam.grading.dto.GradingQueueItemResponse;
import com.edu.exam.grading.dto.QuestionGradingEntryResponse;
import com.edu.exam.grading.entity.GradingAdjustment;
import com.edu.exam.grading.repository.GradingAdjustmentRepository;
import com.edu.exam.grading.service.GradingService;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai hàng đợi chấm tự luận, chấm theo rubric, phúc khảo (append-only {@link GradingAdjustment}),
 * chấm lại và công bố điểm hàng loạt.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GradingServiceImpl implements GradingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final UUID SENTINEL_ID = new UUID(0L, 0L);

    private final ExamAttemptRepository attemptRepository;
    private final AttemptAnswerRepository answerRepository;
    private final GradingAdjustmentRepository adjustmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final ExamSessionAccessProvider sessionAccessProvider;
    private final ClassroomMembershipProvider classroomMembershipProvider;
    private final UserRepository userRepository;
    private final AttemptPaperBuilder paperBuilder;
    private final AttemptAutoGrader autoGrader;
    private final ContentBlockService contentBlockService;

    @Override
    public PageResponse<GradingQueueItemResponse> listGradingQueue(
            UUID examSessionId,
            UUID classroomId,
            AttemptStatus status,
            Pageable pageable,
            UserPrincipal actor
    ) {
        AttemptStatus effectiveStatus = status != null ? status : AttemptStatus.PENDING_MANUAL_GRADING;
        boolean admin = isAdmin(actor);
        boolean filterSessionIds = !admin;
        List<UUID> allowedSessionIds = List.of(SENTINEL_ID);

        if (!admin) {
            if (examSessionId != null) {
                ExamSession session = sessionAccessProvider.requireNonDeletedSession(examSessionId);
                requireManager(session, actor);
                allowedSessionIds = List.of(examSessionId);
            } else {
                List<UUID> managedSessionIds = findManagedSessionIds(actor, classroomId);
                if (managedSessionIds.isEmpty()) {
                    return PageResponse.from(Page.empty(pageable));
                }
                allowedSessionIds = managedSessionIds;
            }
        }

        Page<ExamAttempt> page = attemptRepository.findGradingQueue(
                effectiveStatus,
                examSessionId,
                classroomId,
                filterSessionIds,
                allowedSessionIds,
                pageable
        );

        Set<UUID> sessionIds = page.getContent().stream()
                .map(ExamAttempt::getExamSessionId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, ExamSessionBrief> sessionBriefs = sessionIds.isEmpty()
                ? Map.of()
                : sessionAccessProvider.findBriefsByIds(sessionIds);

        Set<UUID> studentIds = page.getContent().stream()
                .map(ExamAttempt::getStudentId)
                .collect(Collectors.toSet());
        Map<UUID, User> usersById = loadUsers(studentIds);

        return PageResponse.from(page.map(a -> {
            ExamSessionBrief brief = a.getExamSessionId() != null ? sessionBriefs.get(a.getExamSessionId()) : null;
            User student = usersById.get(a.getStudentId());
            return new GradingQueueItemResponse(
                    a.getId(),
                    a.getNumericId(),
                    a.getExamSessionId(),
                    brief != null ? brief.title() : null,
                    a.getClassroomId(),
                    a.getStudentId(),
                    student != null ? student.getUsername() : null,
                    student != null ? student.getFullName() : null,
                    a.getAttemptNumber(),
                    a.getStatus(),
                    a.getGradingStatus(),
                    a.getAutoScore(),
                    a.getManualScore(),
                    a.getTotalScore(),
                    a.getMaxScore(),
                    a.getSubmittedAt()
            );
        }));
    }

    @Override
    public GradingAttemptDetailResponse getAttemptForGrading(UUID attemptId, UserPrincipal actor) {
        ExamAttempt attempt = requireAttempt(attemptId);
        requireManagerForAttempt(attempt, actor);
        List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.getId());
        return buildAttemptDetail(attempt, answers);
    }

    @Override
    public List<QuestionGradingEntryResponse> listQuestionResponsesForGrading(
            UUID sessionId,
            UUID questionId,
            boolean anonymous,
            UserPrincipal actor
    ) {
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(sessionId);
        requireManager(session, actor);

        List<ExamAttempt> attempts = attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS && a.getStatus() != AttemptStatus.CANCELLED)
                .sorted(Comparator.comparing(ExamAttempt::getSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(ExamAttempt::getId))
                .toList();

        if (attempts.isEmpty()) {
            return List.of();
        }

        Map<UUID, ExamAttempt> attemptById = attempts.stream()
                .collect(Collectors.toMap(ExamAttempt::getId, Function.identity()));
        List<AttemptAnswer> answers = answerRepository.findByAttemptIdInAndQuestionId(attemptById.keySet(), questionId);
        Map<UUID, AttemptAnswer> answerByAttemptId = answers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getAttemptId, Function.identity(), (a, b) -> a));

        Set<UUID> fileIds = new LinkedHashSet<>();
        for (AttemptAnswer ans : answers) {
            contentBlockService.collectFileIds(ans.getTeacherFeedback(), fileIds);
        }
        Map<UUID, String> resolvedUrls = contentBlockService.resolveUrls(fileIds);

        Map<UUID, User> usersById = anonymous
                ? Map.of()
                : loadUsers(attempts.stream().map(ExamAttempt::getStudentId).collect(Collectors.toSet()));

        List<QuestionGradingEntryResponse> result = new ArrayList<>();
        int index = 0;
        for (ExamAttempt attempt : attempts) {
            AttemptAnswer ans = answerByAttemptId.get(attempt.getId());
            if (ans == null) {
                continue;
            }
            index++;
            User student = anonymous ? null : usersById.get(attempt.getStudentId());
            String displayLabel = anonymous
                    ? "Thí sinh #" + index
                    : resolveDisplayName(student);

            result.add(new QuestionGradingEntryResponse(
                    attempt.getId(),
                    ans.getId(),
                    displayLabel,
                    anonymous ? null : attempt.getStudentId(),
                    ans.getResponsePayload(),
                    ans.getAttachmentFileIds(),
                    ans.getMaxPoints(),
                    ans.getFinalScore(),
                    ans.getGradingStatus(),
                    contentBlockService.enrichMediaUrls(ans.getTeacherFeedback(), resolvedUrls),
                    ans.getRubricScores(),
                    attempt.getSubmittedAt()
            ));
        }
        return result;
    }

    @Override
    @Transactional
    public GradingAttemptDetailResponse gradeAnswer(
            UUID attemptId,
            UUID answerId,
            GradeAnswerRequest request,
            UserPrincipal actor
    ) {
        ExamAttempt attempt = requireAttempt(attemptId);
        requireManagerForAttempt(attempt, actor);
        ensureGradableState(attempt);

        AttemptAnswer answer = answerRepository.findByIdAndAttemptId(answerId, attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.ATTEMPT_ANSWER_NOT_FOUND));

        BigDecimal maxPoints = scale(answer.getMaxPoints() != null ? answer.getMaxPoints() : BigDecimal.ZERO);
        BigDecimal newScore = scale(request.score());
        if (newScore.compareTo(BigDecimal.ZERO) < 0 || newScore.compareTo(maxPoints) > 0) {
            throw new AppException(
                    ErrorCode.GRADING_INVALID_SCORE,
                    "Score must be between 0.00 and " + maxPoints
            );
        }

        Map<UUID, SnapshotQuestion> questionsById = flattenQuestionsById(attempt);
        SnapshotQuestion snapshotQuestion = questionsById.get(answer.getQuestionId());
        validateRubricScores(request.rubricScores(), newScore, snapshotQuestion);

        List<ContentBlock> normalizedFeedback = contentBlockService.normalizeAndValidateSingle(
                request.teacherFeedback(), false, "teacherFeedback", actor
        );

        BigDecimal previousScore = answer.getFinalScore();
        Instant now = Instant.now();

        GradingAdjustment adjustment = GradingAdjustment.builder()
                .attemptId(attempt.getId())
                .attemptAnswerId(answer.getId())
                .previousScore(previousScore)
                .newScore(newScore)
                .rubricScores(request.rubricScores())
                .reason(trimToNull(request.reason()))
                .gradedBy(actor.getId())
                .build();
        adjustmentRepository.save(adjustment);

        answer.setManualScore(newScore);
        answer.setFinalScore(newScore);
        answer.setCorrect(maxPoints.compareTo(BigDecimal.ZERO) > 0
                ? newScore.compareTo(maxPoints) == 0
                : Boolean.TRUE);
        answer.setGradingStatus(AnswerGradingStatus.MANUALLY_GRADED);
        answer.setTeacherFeedback(normalizedFeedback.isEmpty() ? null : normalizedFeedback);
        answer.setRubricScores(request.rubricScores());
        answer.setGradedBy(actor.getId());
        answer.setGradedAt(now);
        answerRepository.save(answer);

        List<AttemptAnswer> allAnswers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.getId());
        recalculateAndUpdateAttempt(attempt, allAnswers);
        attemptRepository.save(attempt);

        return buildAttemptDetail(attempt, allAnswers);
    }

    @Override
    @Transactional
    public GradingAttemptDetailResponse regradeAttempt(UUID attemptId, boolean overrideManual, UserPrincipal actor) {
        ExamAttempt attempt = requireAttempt(attemptId);
        ExamSession session = requireManagerForAttempt(attempt, actor);
        ensureGradableState(attempt);

        List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.getId());
        Map<UUID, BigDecimal> previousScores = new HashMap<>();
        Set<UUID> overriddenIds = new LinkedHashSet<>();

        for (AttemptAnswer ans : answers) {
            previousScores.put(ans.getId(), ans.getFinalScore());
            if (overrideManual && ans.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED) {
                overriddenIds.add(ans.getId());
                ans.setGradingStatus(AnswerGradingStatus.UNGRADED);
                ans.setManualScore(null);
                ans.setRubricScores(null);
                ans.setGradedBy(null);
                ans.setGradedAt(null);
            }
        }

        GradingPolicy policy = session != null ? session.getGradingPolicy() : GradingPolicy.defaultPolicy();
        AttemptAutoGrader.AttemptGradeSummary summary = autoGrader.gradeAttempt(attempt, answers, policy);
        answerRepository.saveAll(answers);

        for (AttemptAnswer ans : answers) {
            BigDecimal prev = previousScores.get(ans.getId());
            BigDecimal curr = ans.getFinalScore();
            boolean changed = (prev == null && curr != null)
                    || (prev != null && curr == null)
                    || (prev != null && curr != null && prev.compareTo(curr) != 0);
            if (changed && overriddenIds.contains(ans.getId()) && curr != null) {
                adjustmentRepository.save(GradingAdjustment.builder()
                        .attemptId(attempt.getId())
                        .attemptAnswerId(ans.getId())
                        .previousScore(prev)
                        .newScore(curr)
                        .reason("Regraded (overrideManual=true)")
                        .gradedBy(actor.getId())
                        .build());
            }
        }

        attempt.setAutoScore(summary.autoScore());
        attempt.setManualScore(summary.manualScore());
        attempt.setTotalScore(summary.totalScore());
        if (summary.hasPendingManual()) {
            attempt.setStatus(AttemptStatus.PENDING_MANUAL_GRADING);
            if (attempt.getGradingStatus() != AttemptGradingStatus.PUBLISHED) {
                attempt.setGradingStatus(AttemptGradingStatus.PENDING_MANUAL);
            }
        } else {
            boolean hasManual = answers.stream().anyMatch(a -> a.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED);
            attempt.setStatus(hasManual ? AttemptStatus.GRADED : AttemptStatus.AUTO_GRADED);
            if (attempt.getGradingStatus() != AttemptGradingStatus.PUBLISHED) {
                attempt.setGradingStatus(hasManual ? AttemptGradingStatus.COMPLETED : AttemptGradingStatus.AUTO_GRADED);
            }
        }
        attemptRepository.save(attempt);

        return buildAttemptDetail(attempt, answers);
    }

    @Override
    @Transactional
    public Map<String, Integer> publishSessionGrades(UUID sessionId, UserPrincipal actor) {
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(sessionId);
        requireManager(session, actor);

        List<ExamAttempt> attempts = attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId);
        List<ExamAttempt> toPublish = new ArrayList<>();
        for (ExamAttempt attempt : attempts) {
            if (attempt.getGradingStatus() == AttemptGradingStatus.PUBLISHED) {
                continue;
            }
            boolean ready = attempt.getStatus() == AttemptStatus.AUTO_GRADED
                    || attempt.getStatus() == AttemptStatus.GRADED
                    || attempt.getGradingStatus() == AttemptGradingStatus.AUTO_GRADED
                    || attempt.getGradingStatus() == AttemptGradingStatus.COMPLETED;
            if (ready) {
                attempt.setGradingStatus(AttemptGradingStatus.PUBLISHED);
                toPublish.add(attempt);
            }
        }

        if (!toPublish.isEmpty()) {
            attemptRepository.saveAll(toPublish);
        }
        return Map.of("publishedCount", toPublish.size());
    }

    @Override
    public List<GradingAdjustmentResponse> listAdjustments(UUID attemptId, UserPrincipal actor) {
        ExamAttempt attempt = requireAttempt(attemptId);
        requireManagerForAttempt(attempt, actor);

        List<GradingAdjustment> adjustments = adjustmentRepository.findByAttemptIdOrderByCreatedAtDesc(attemptId);
        if (adjustments.isEmpty()) {
            return List.of();
        }
        Set<UUID> graderIds = adjustments.stream()
                .map(GradingAdjustment::getGradedBy)
                .collect(Collectors.toSet());
        Map<UUID, User> usersById = loadUsers(graderIds);

        return adjustments.stream()
                .map(adj -> new GradingAdjustmentResponse(
                        adj.getId(),
                        adj.getAttemptId(),
                        adj.getAttemptAnswerId(),
                        adj.getPreviousScore(),
                        adj.getNewScore(),
                        adj.getRubricScores(),
                        adj.getReason(),
                        adj.getGradedBy(),
                        resolveDisplayName(usersById.get(adj.getGradedBy())),
                        adj.getCreatedAt()
                ))
                .toList();
    }

    private GradingAttemptDetailResponse buildAttemptDetail(ExamAttempt attempt, List<AttemptAnswer> answers) {
        Map<UUID, SnapshotQuestion> questionsById = flattenQuestionsById(attempt);
        Set<UUID> fileIds = new LinkedHashSet<>();
        for (AttemptAnswer ans : answers) {
            SnapshotQuestion sq = questionsById.get(ans.getQuestionId());
            if (sq != null) {
                contentBlockService.collectFileIds(sq.content(), fileIds);
                contentBlockService.collectFileIds(sq.solution(), fileIds);
            }
            contentBlockService.collectFileIds(ans.getTeacherFeedback(), fileIds);
        }
        Map<UUID, String> resolvedUrls = contentBlockService.resolveUrls(fileIds);

        User student = userRepository.findById(attempt.getStudentId()).orElse(null);

        List<GradingAnswerItem> answerItems = answers.stream()
                .map(ans -> {
                    SnapshotQuestion sq = questionsById.get(ans.getQuestionId());
                    return new GradingAnswerItem(
                            ans.getId(),
                            ans.getQuestionId(),
                            ans.getQuestionOrder(),
                            ans.getQuestionType(),
                            sq != null ? contentBlockService.enrichMediaUrls(sq.content(), resolvedUrls) : null,
                            sq != null ? sq.payload() : null,
                            sq != null ? sq.answerKey() : null,
                            sq != null ? contentBlockService.enrichMediaUrls(sq.solution(), resolvedUrls) : null,
                            ans.getResponsePayload(),
                            ans.getAttachmentFileIds(),
                            ans.getMaxPoints(),
                            ans.getAutoScore(),
                            ans.getManualScore(),
                            ans.getFinalScore(),
                            ans.getCorrect(),
                            ans.getGradingStatus(),
                            contentBlockService.enrichMediaUrls(ans.getTeacherFeedback(), resolvedUrls),
                            ans.getRubricScores(),
                            ans.getGradedBy(),
                            ans.getGradedAt()
                    );
                })
                .toList();

        String examTitle = attempt.getPaperSnapshot() != null ? attempt.getPaperSnapshot().title() : null;
        return new GradingAttemptDetailResponse(
                attempt.getId(),
                attempt.getNumericId(),
                attempt.getExamSessionId(),
                attempt.getExamId(),
                examTitle,
                attempt.getStudentId(),
                resolveDisplayName(student),
                student != null ? student.getEmail() : null,
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                attempt.getGradingStatus(),
                attempt.getAutoScore(),
                attempt.getManualScore(),
                attempt.getTotalScore(),
                attempt.getMaxScore(),
                attempt.getSubmittedAt(),
                answerItems
        );
    }

    private void recalculateAndUpdateAttempt(ExamAttempt attempt, List<AttemptAnswer> allAnswers) {
        BigDecimal autoScore = ZERO;
        BigDecimal manualScore = ZERO;
        boolean hasPendingManual = false;

        for (AttemptAnswer ans : allAnswers) {
            if (ans.getGradingStatus() == AnswerGradingStatus.PENDING_MANUAL) {
                hasPendingManual = true;
            } else if (ans.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED && ans.getFinalScore() != null) {
                manualScore = manualScore.add(ans.getFinalScore());
            } else if (ans.getGradingStatus() == AnswerGradingStatus.AUTO_GRADED && ans.getFinalScore() != null) {
                autoScore = autoScore.add(ans.getFinalScore());
            }
        }

        attempt.setAutoScore(scale(autoScore));
        attempt.setManualScore(scale(manualScore));
        attempt.setTotalScore(scale(autoScore.add(manualScore)));

        if (hasPendingManual) {
            attempt.setStatus(AttemptStatus.PENDING_MANUAL_GRADING);
            if (attempt.getGradingStatus() != AttemptGradingStatus.PUBLISHED) {
                attempt.setGradingStatus(AttemptGradingStatus.PENDING_MANUAL);
            }
        } else {
            attempt.setStatus(AttemptStatus.GRADED);
            if (attempt.getGradingStatus() != AttemptGradingStatus.PUBLISHED) {
                attempt.setGradingStatus(AttemptGradingStatus.COMPLETED);
            }
        }
    }

    private void validateRubricScores(
            List<RubricScoreItem> rubricScores,
            BigDecimal expectedTotal,
            SnapshotQuestion question
    ) {
        if (rubricScores == null || rubricScores.isEmpty()) {
            return;
        }
        List<EssayRubricItem> rubric = (question != null && question.payload() instanceof QuestionPayload.EssayPayload ep)
                ? ep.rubric()
                : null;

        BigDecimal sum = ZERO;
        for (RubricScoreItem item : rubricScores) {
            if (item == null || item.awardedPoints() == null || item.awardedPoints().compareTo(BigDecimal.ZERO) < 0) {
                throw new AppException(ErrorCode.GRADING_INVALID_SCORE, "Each rubric score must be non-negative");
            }
            if (rubric != null && !rubric.isEmpty()) {
                if (item.rubricIndex() < 0 || item.rubricIndex() >= rubric.size()) {
                    throw new AppException(
                            ErrorCode.GRADING_INVALID_SCORE,
                            "rubricIndex " + item.rubricIndex() + " is out of bounds"
                    );
                }
                BigDecimal criterionMax = rubric.get(item.rubricIndex()).points();
                if (criterionMax != null && item.awardedPoints().compareTo(criterionMax) > 0) {
                    throw new AppException(
                            ErrorCode.GRADING_INVALID_SCORE,
                            "Rubric item " + item.rubricIndex() + " exceeds max points " + criterionMax
                    );
                }
            }
            sum = sum.add(item.awardedPoints());
        }
        BigDecimal scaledSum = scale(sum);
        if (scaledSum.compareTo(expectedTotal) != 0) {
            throw new AppException(
                    ErrorCode.GRADING_INVALID_SCORE,
                    "Sum of rubricScores (" + scaledSum + ") must equal score (" + expectedTotal + ")"
            );
        }
    }

    private List<UUID> findManagedSessionIds(UserPrincipal actor, UUID classroomIdFilter) {
        List<UUID> managedClassroomIds = classroomMembershipProvider.findActiveClassroomIdsByUser(actor.getId())
                .stream()
                .filter(cid -> classroomMembershipProvider.isTeacherOrOwner(cid, actor.getId()))
                .toList();

        Specification<ExamSession> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            preds.add(cb.notEqual(root.get("status"), ExamSessionStatus.DELETED));
            if (classroomIdFilter != null) {
                preds.add(cb.equal(root.get("classroomId"), classroomIdFilter));
            }
            if (managedClassroomIds.isEmpty()) {
                preds.add(cb.equal(root.get("ownerId"), actor.getId()));
            } else {
                preds.add(cb.or(
                        cb.equal(root.get("ownerId"), actor.getId()),
                        root.get("classroomId").in(managedClassroomIds)
                ));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };

        return sessionRepository.findAll(spec).stream()
                .map(ExamSession::getId)
                .toList();
    }

    private ExamAttempt requireAttempt(UUID attemptId) {
        return attemptRepository.findByIdAndDeletedAtIsNull(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.ATTEMPT_NOT_FOUND));
    }

    private ExamSession requireManagerForAttempt(ExamAttempt attempt, UserPrincipal actor) {
        if (attempt.getExamSessionId() == null) {
            if (!isAdmin(actor)) {
                throw new AppException(ErrorCode.FORBIDDEN, "Only administrators can grade standalone practice attempts");
            }
            return null;
        }
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId());
        requireManager(session, actor);
        return session;
    }

    private void requireManager(ExamSession session, UserPrincipal actor) {
        if (!sessionAccessProvider.isManager(session, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to grade this exam session");
        }
    }

    private void ensureGradableState(ExamAttempt attempt) {
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS || attempt.getStatus() == AttemptStatus.CANCELLED) {
            throw new AppException(
                    ErrorCode.ATTEMPT_INVALID_STATE,
                    "Attempt in state " + attempt.getStatus() + " cannot be graded"
            );
        }
    }

    private Map<UUID, SnapshotQuestion> flattenQuestionsById(ExamAttempt attempt) {
        if (attempt.getPaperSnapshot() == null) {
            return Map.of();
        }
        Map<UUID, SnapshotQuestion> map = new LinkedHashMap<>();
        for (SnapshotQuestion q : paperBuilder.flattenQuestions(attempt.getPaperSnapshot())) {
            map.putIfAbsent(q.questionId(), q);
        }
        return map;
    }

    private Map<UUID, User> loadUsers(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private String resolveDisplayName(User user) {
        if (user == null) {
            return null;
        }
        return (user.getFullName() != null && !user.getFullName().isBlank())
                ? user.getFullName()
                : user.getUsername();
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
