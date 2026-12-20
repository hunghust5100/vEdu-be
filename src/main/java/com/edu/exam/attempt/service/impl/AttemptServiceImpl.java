package com.edu.exam.attempt.service.impl;

import com.edu.exam.attempt.dto.AttemptPaperResponse;
import com.edu.exam.attempt.dto.AttemptResultResponse;
import com.edu.exam.attempt.dto.AttemptResultResponse.ResultAnswerItem;
import com.edu.exam.attempt.dto.AttemptSummaryResponse;
import com.edu.exam.attempt.dto.CheckPracticeAnswerRequest;
import com.edu.exam.attempt.dto.CheckPracticeAnswerResponse;
import com.edu.exam.attempt.dto.LogAttemptEventRequest;
import com.edu.exam.attempt.dto.SaveAttemptAnswersRequest;
import com.edu.exam.attempt.dto.SaveAttemptAnswersRequest.AnswerEntry;
import com.edu.exam.attempt.dto.StartPracticeAttemptRequest;
import com.edu.exam.attempt.dto.StartSessionAttemptRequest;
import com.edu.exam.attempt.entity.AnswerGradingStatus;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.AttemptEventLog;
import com.edu.exam.attempt.entity.AttemptEventType;
import com.edu.exam.attempt.entity.AttemptGradingStatus;
import com.edu.exam.attempt.entity.AttemptMode;
import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.model.PracticeAttemptConfig;
import com.edu.exam.attempt.model.StudentResponse;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.AttemptEventLogRepository;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptAutoGrader;
import com.edu.exam.attempt.service.AttemptAutoGrader.AttemptGradeSummary;
import com.edu.exam.attempt.service.AttemptAutoGrader.GradeItemResult;
import com.edu.exam.attempt.service.AttemptCompletionHook;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.attempt.service.AttemptPaperSanitizer;
import com.edu.exam.attempt.service.AttemptService;
import com.edu.exam.attempt.service.PracticeExamAccessHook;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamStatus;
import com.edu.exam.exam.repository.ExamRepository;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ExamSessionAssignee;
import com.edu.exam.examsession.entity.ExamSessionStatus;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.GradingPolicy;
import com.edu.exam.examsession.model.ResultVisibilityPolicy;
import com.edu.exam.examsession.model.ResultVisibilityWhen;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.examsession.service.ExamSnapshotBuilder;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.UserRole;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Động cơ làm bài thống nhất 2 chế độ {@link AttemptMode#EXAM_SESSION} và {@link AttemptMode#PRACTICE}.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttemptServiceImpl implements AttemptService {

    private static final Set<String> ALLOWED_SUBMISSION_EXACT_MIMES = Set.of("application/pdf");
    private static final Set<String> ALLOWED_SUBMISSION_MIME_PREFIXES = Set.of("image/");

    private final ExamAttemptRepository attemptRepository;
    private final AttemptAnswerRepository answerRepository;
    private final AttemptEventLogRepository eventLogRepository;
    private final ExamRepository examRepository;
    private final ExamSessionAccessProvider sessionAccessProvider;
    private final ExamSnapshotBuilder snapshotBuilder;
    private final AttemptPaperBuilder paperBuilder;
    private final AttemptPaperSanitizer paperSanitizer;
    private final ObjectProvider<AttemptAutoGrader> autoGraderProvider;
    private final List<PracticeExamAccessHook> practiceExamAccessHooks;
    private final List<AttemptCompletionHook> completionHooks;
    private final FileStorageService fileStorageService;
    private final ContentBlockService contentBlockService;
    private final NumericIdGenerator numericIdGenerator;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    @Transactional
    public AttemptPaperResponse startSessionAttempt(
            UUID sessionId,
            StartSessionAttemptRequest request,
            UserPrincipal actor
    ) {
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(sessionId);
        boolean isMgr = sessionAccessProvider.isManager(session, actor);
        if (!isMgr && !sessionAccessProvider.canStudentAccessSession(session, actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You are not eligible to take this exam session");
        }

        // Resume lượt thi IN_PROGRESS nếu còn hạn
        var existingOpt = attemptRepository
                .findFirstByExamSessionIdAndStudentIdAndStatusAndDeletedAtIsNullOrderByStartedAtDesc(
                        sessionId, actor.getId(), AttemptStatus.IN_PROGRESS
                );
        if (existingOpt.isPresent()) {
            ExamAttempt existing = existingOpt.get();
            Instant graceEnd = existing.getExpiresAt() != null
                    ? existing.getExpiresAt().plusSeconds(session.getLateGraceSeconds())
                    : null;
            if (graceEnd == null || !Instant.now().isAfter(graceEnd)) {
                List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(existing.getId());
                return paperSanitizer.toSanitizedPaper(existing, answers);
            }
        }

        if (session.getStatus() != ExamSessionStatus.PUBLISHED) {
            throw new AppException(ErrorCode.EXAM_SESSION_NOT_OPEN, "Exam session is not published");
        }
        Instant now = Instant.now();
        if (session.getOpenAt() != null && now.isBefore(session.getOpenAt())) {
            throw new AppException(ErrorCode.EXAM_SESSION_NOT_OPEN);
        }
        if (session.getCloseAt() != null && now.isAfter(session.getCloseAt())) {
            throw new AppException(ErrorCode.EXAM_SESSION_CLOSED);
        }

        String rawPassword = request != null ? request.accessPassword() : null;
        if (!isMgr && !sessionAccessProvider.verifyPasswordIfRequired(session, rawPassword)) {
            throw new AppException(ErrorCode.EXAM_SESSION_PASSWORD_INVALID);
        }

        var assigneeOpt = sessionAccessProvider.findAssignee(sessionId, actor.getId());
        int extraTime = assigneeOpt.map(ExamSessionAssignee::getExtraTimeMinutes).orElse(0);
        int extraAttempts = assigneeOpt.map(ExamSessionAssignee::getExtraAttempts).orElse(0);
        int maxAllowed = session.getMaxAttempts() == 0 ? 0 : session.getMaxAttempts() + extraAttempts;
        long used = attemptRepository.countByExamSessionIdAndStudentIdAndDeletedAtIsNull(sessionId, actor.getId());
        if (maxAllowed > 0 && used >= maxAllowed) {
            throw new AppException(ErrorCode.EXAM_SESSION_MAX_ATTEMPTS_REACHED);
        }

        ExamSnapshot sourceSnapshot = session.getExamSnapshot();
        if (sourceSnapshot == null) {
            throw new AppException(ErrorCode.EXAM_SESSION_INVALID_STATE, "Exam session does not have a frozen snapshot");
        }

        long shuffleSeed = secureRandom.nextLong();
        ExamSnapshot paper = paperBuilder.buildPaper(
                sourceSnapshot, shuffleSeed, session.isShuffleQuestions(), session.isShuffleOptions(), null, null
        );
        Instant expiresAt = now.plusSeconds((session.getDurationMinutes() + extraTime) * 60L);
        if (session.getCloseAt() != null && expiresAt.isAfter(session.getCloseAt())) {
            expiresAt = session.getCloseAt();
        }

        ExamAttempt attempt = ExamAttempt.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM_ATTEMPT))
                .mode(AttemptMode.EXAM_SESSION)
                .examId(session.getExamId())
                .examSessionId(session.getId())
                .classroomId(session.getClassroomId())
                .courseId(request != null && request.courseId() != null ? request.courseId() : session.getCourseId())
                .lessonId(request != null && request.lessonId() != null ? request.lessonId() : session.getLessonId())
                .studentId(actor.getId())
                .attemptNumber((int) used + 1)
                .status(AttemptStatus.IN_PROGRESS)
                .startedAt(now)
                .expiresAt(expiresAt)
                .shuffleSeed(shuffleSeed)
                .paperSnapshot(paper)
                .maxScore(paper.totalPoints())
                .gradingStatus(AttemptGradingStatus.NOT_STARTED)
                .build();

        ExamAttempt saved = attemptRepository.save(attempt);
        List<AttemptAnswer> preSeeded = initializeAnswerRows(saved);
        logEventInternal(saved.getId(), AttemptEventType.STARTED, Map.of("mode", "EXAM_SESSION"), now);
        return paperSanitizer.toSanitizedPaper(saved, preSeeded);
    }

    @Override
    @Transactional
    public AttemptPaperResponse startPracticeAttempt(
            UUID examId,
            StartPracticeAttemptRequest request,
            UserPrincipal actor
    ) {
        Exam exam = examRepository.findByIdAndStatusNot(examId, ExamStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.EXAM_NOT_FOUND));
        UUID lessonId = request != null ? request.lessonId() : null;
        if (!canPracticeExam(exam, lessonId, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to practice this exam");
        }
        if (exam.getStatus() != ExamStatus.PUBLISHED) {
            throw new AppException(ErrorCode.EXAM_INVALID_STATE, "Only PUBLISHED exams can be practiced");
        }

        PracticeAttemptConfig config = request != null && request.config() != null
                ? request.config()
                : new PracticeAttemptConfig(null, true, false, false, null, null, null);

        Set<UUID> sectionFilter = config.sectionIds() != null && !config.sectionIds().isEmpty()
                ? new LinkedHashSet<>(config.sectionIds())
                : null;
        Set<UUID> wrongQuestionFilter = resolveRetryWrongFilter(config.retryWrongFromAttemptId(), actor);

        ExamSnapshot sourceSnapshot = snapshotBuilder.buildSnapshot(exam);
        long shuffleSeed = secureRandom.nextLong();
        ExamSnapshot paper = paperBuilder.buildPaper(
                sourceSnapshot,
                shuffleSeed,
                config.effectiveShuffleQuestions(),
                config.effectiveShuffleOptions(),
                sectionFilter,
                wrongQuestionFilter
        );
        if (paper.totalQuestions() == 0) {
            throw new AppException(ErrorCode.ATTEMPT_INVALID_STATE, "No questions match the selected practice criteria");
        }

        Instant now = Instant.now();
        Instant expiresAt = (config.durationMinutes() != null && config.durationMinutes() > 0)
                ? now.plusSeconds(config.durationMinutes() * 60L)
                : null;
        long used = attemptRepository.countByExamIdAndModeAndStudentIdAndDeletedAtIsNull(
                examId, AttemptMode.PRACTICE, actor.getId()
        );

        ExamAttempt attempt = ExamAttempt.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.EXAM_ATTEMPT))
                .mode(AttemptMode.PRACTICE)
                .examId(examId)
                .examSessionId(null)
                .classroomId(request != null ? request.classroomId() : null)
                .courseId(request != null ? request.courseId() : null)
                .lessonId(lessonId)
                .studentId(actor.getId())
                .attemptNumber((int) used + 1)
                .status(AttemptStatus.IN_PROGRESS)
                .startedAt(now)
                .expiresAt(expiresAt)
                .shuffleSeed(shuffleSeed)
                .paperSnapshot(paper)
                .maxScore(paper.totalPoints())
                .gradingStatus(AttemptGradingStatus.NOT_STARTED)
                .practiceConfig(config)
                .build();

        ExamAttempt saved = attemptRepository.save(attempt);
        List<AttemptAnswer> preSeeded = initializeAnswerRows(saved);
        logEventInternal(saved.getId(), AttemptEventType.STARTED, Map.of("mode", "PRACTICE"), now);
        return paperSanitizer.toSanitizedPaper(saved, preSeeded);
    }

    @Override
    public PageResponse<AttemptSummaryResponse> listMyAttempts(
            AttemptMode mode,
            UUID examId,
            UUID examSessionId,
            AttemptStatus status,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Page<ExamAttempt> page = attemptRepository.searchStudentAttempts(
                actor.getId(), mode, examId, examSessionId, status, pageable
        );
        return PageResponse.from(page.map(a -> new AttemptSummaryResponse(
                a.getId(), a.getNumericId(), a.getMode(), a.getExamId(), a.getExamSessionId(),
                a.getPaperSnapshot() != null ? a.getPaperSnapshot().title() : null,
                a.getClassroomId(), a.getCourseId(), a.getLessonId(),
                a.getAttemptNumber(), a.getStatus(), a.getGradingStatus(),
                shouldHideScoreForStudentSummary(a) ? null : a.getTotalScore(),
                a.getMaxScore(), a.getStartedAt(), a.getExpiresAt(), a.getSubmittedAt(), a.getDurationSeconds()
        )));
    }

    @Override
    public AttemptPaperResponse getAttemptPaper(UUID attemptId, UserPrincipal actor) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwnerOrCanReadAll(attempt, actor);
        List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId);
        return paperSanitizer.toSanitizedPaper(attempt, answers);
    }

    @Override
    @Transactional
    public AttemptPaperResponse saveAnswers(
            UUID attemptId,
            SaveAttemptAnswersRequest request,
            UserPrincipal actor
    ) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwner(attempt, actor);
        assertInProgressAndWithinTime(attempt);

        Map<UUID, SnapshotQuestion> snapshotByQ = paperBuilder.flattenQuestions(attempt.getPaperSnapshot()).stream()
                .collect(Collectors.toMap(SnapshotQuestion::questionId, Function.identity()));
        Map<UUID, AttemptAnswer> existingByQ = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId).stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, Function.identity()));

        Instant now = Instant.now();
        for (AnswerEntry entry : request.answers()) {
            SnapshotQuestion sq = snapshotByQ.get(entry.questionId());
            if (sq == null) {
                throw new AppException(ErrorCode.ATTEMPT_ANSWER_NOT_FOUND, "Question is not part of this attempt: " + entry.questionId());
            }
            if (entry.response() != null && entry.response().questionType() != sq.type()) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST,
                        "Response type " + entry.response().questionType() + " does not match question type " + sq.type()
                );
            }
            if (entry.attachmentFileIds() != null && !entry.attachmentFileIds().isEmpty()) {
                for (UUID fid : entry.attachmentFileIds()) {
                    fileStorageService.validateAccessibleFileWithMimeWhitelist(
                            fid, ALLOWED_SUBMISSION_EXACT_MIMES, ALLOWED_SUBMISSION_MIME_PREFIXES, actor
                    );
                }
            }

            AttemptAnswer ans = existingByQ.get(entry.questionId());
            if (ans == null) {
                ans = AttemptAnswer.builder()
                        .attemptId(attemptId)
                        .questionId(sq.questionId())
                        .questionOrder(sq.questionOrder())
                        .questionType(sq.type())
                        .topicId(sq.topicId())
                        .difficultyLevel(sq.difficultyLevel())
                        .maxPoints(sq.maxPoints())
                        .gradingStatus(AnswerGradingStatus.UNGRADED)
                        .build();
                existingByQ.put(sq.questionId(), ans);
            }
            if (entry.response() != null) {
                ans.setResponsePayload(entry.response());
                ans.setAnsweredAt(now);
            }
            if (entry.attachmentFileIds() != null) {
                ans.setAttachmentFileIds(entry.attachmentFileIds());
                ans.setAnsweredAt(now);
            }
            if (entry.flagged() != null) {
                ans.setFlagged(entry.flagged());
            }
            answerRepository.save(ans);
        }

        List<AttemptAnswer> updated = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId);
        return paperSanitizer.toSanitizedPaper(attempt, updated);
    }

    @Override
    @Transactional
    public CheckPracticeAnswerResponse checkPracticeAnswer(
            UUID attemptId,
            UUID questionId,
            CheckPracticeAnswerRequest request,
            UserPrincipal actor
    ) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwner(attempt, actor);
        if (attempt.getMode() != AttemptMode.PRACTICE
                || attempt.getPracticeConfig() == null
                || !attempt.getPracticeConfig().effectiveInstantFeedback()) {
            throw new AppException(ErrorCode.ATTEMPT_CHECK_NOT_ALLOWED);
        }

        SnapshotQuestion sq = paperBuilder.flattenQuestions(attempt.getPaperSnapshot()).stream()
                .filter(q -> q.questionId().equals(questionId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.ATTEMPT_ANSWER_NOT_FOUND));

        StudentResponse response = request != null ? request.response() : null;
        AttemptAnswer ans = answerRepository.findByAttemptIdAndQuestionId(attemptId, questionId)
                .orElseThrow(() -> new AppException(ErrorCode.ATTEMPT_ANSWER_NOT_FOUND));
        if (response != null) {
            if (response.questionType() != sq.type()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Response type does not match question type");
            }
            ans.setResponsePayload(response);
            ans.setAnsweredAt(Instant.now());
        } else {
            response = ans.getResponsePayload();
        }
        if (request != null && request.attachmentFileIds() != null) {
            for (UUID fid : request.attachmentFileIds()) {
                fileStorageService.validateAccessibleFileWithMimeWhitelist(
                        fid, ALLOWED_SUBMISSION_EXACT_MIMES, ALLOWED_SUBMISSION_MIME_PREFIXES, actor
                );
            }
            ans.setAttachmentFileIds(request.attachmentFileIds());
        }

        AttemptAutoGrader grader = requireGrader();
        GradingPolicy policy = attempt.getPracticeConfig().effectiveGradingPolicy();
        GradeItemResult graded = grader.gradeSingle(sq, response, policy);
        ans.setAutoScore(graded.earnedScore());
        ans.setFinalScore(graded.earnedScore());
        ans.setCorrect(graded.correct());
        ans.setGradingStatus(graded.gradingStatus());
        answerRepository.save(ans);

        List<ContentBlock> solution = contentBlockService.resolveSingleBlockList(sq.solution(), true);
        return new CheckPracticeAnswerResponse(
                questionId, graded.correct(), graded.earnedScore(), sq.maxPoints(),
                graded.gradingStatus(), sq.answerKey(), solution
        );
    }

    @Override
    @Transactional
    public void logEvent(UUID attemptId, LogAttemptEventRequest request, UserPrincipal actor) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwner(attempt, actor);
        logEventInternal(attemptId, request.eventType(), request.metadata(), Instant.now());
    }

    @Override
    @Transactional
    public AttemptResultResponse submitAttempt(UUID attemptId, UserPrincipal actor) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwner(attempt, actor);

        // Idempotent: nếu đã nộp rồi thì trả thẳng kết quả hiện tại (hoặc biên lai nộp bài nếu điểm chưa công bố)
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return buildResultResponse(attempt, actor, false);
        }

        Instant now = Instant.now();
        int durationSec = (int) Math.max(0, Duration.between(attempt.getStartedAt(), now).getSeconds());
        int updatedRows = attemptRepository.markSubmittedIfInProgress(attemptId, now, durationSec);
        if (updatedRows == 0) {
            // Đã được nộp bởi request song song hoặc AttemptAutoSubmitJob
            ExamAttempt reloaded = requireNonDeleted(attemptId);
            return buildResultResponse(reloaded, actor, false);
        }

        ExamAttempt submitted = requireNonDeleted(attemptId);
        logEventInternal(attemptId, AttemptEventType.SUBMITTED, null, now);
        gradeAndFinalizeSubmittedAttempt(submitted);

        for (AttemptCompletionHook hook : completionHooks) {
            hook.onAttemptSubmitted(
                    actor, submitted.getMode(), submitted.getExamId(),
                    submitted.getExamSessionId(), submitted.getLessonId()
            );
        }
        return buildResultResponse(submitted, actor, false);
    }

    @Override
    public AttemptResultResponse getAttemptResult(UUID attemptId, UserPrincipal actor) {
        ExamAttempt attempt = requireNonDeleted(attemptId);
        assertOwnerOrCanReadAll(attempt, actor);
        return buildResultResponse(attempt, actor, true);
    }

    @Override
    @Transactional
    public int autoSubmitExpiredAttempts(int batchSize) {
        Instant now = Instant.now();
        List<ExamAttempt> expired = attemptRepository.findExpiredInProgressForUpdate(now, batchSize);
        if (expired.isEmpty()) {
            return 0;
        }
        for (ExamAttempt attempt : expired) {
            int durationSec = (int) Math.max(0, Duration.between(attempt.getStartedAt(), now).getSeconds());
            attempt.setStatus(AttemptStatus.SUBMITTED);
            attempt.setSubmittedAt(now);
            attempt.setDurationSeconds(durationSec);
            attemptRepository.save(attempt);
            logEventInternal(attempt.getId(), AttemptEventType.AUTO_SUBMITTED, null, now);
            gradeAndFinalizeSubmittedAttempt(attempt);
        }
        return expired.size();
    }

    // ---- Internal Helpers ----

    private void gradeAndFinalizeSubmittedAttempt(ExamAttempt attempt) {
        AttemptAutoGrader grader = autoGraderProvider.getIfAvailable();
        if (grader == null) {
            return;
        }
        List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.getId());
        GradingPolicy policy = resolveGradingPolicy(attempt);
        AttemptGradeSummary summary = grader.gradeAttempt(attempt, answers, policy);
        answerRepository.saveAll(answers);

        attempt.setAutoScore(summary.autoScore());
        attempt.setManualScore(summary.manualScore());
        attempt.setTotalScore(summary.totalScore());
        if (summary.hasPendingManual()) {
            attempt.setStatus(AttemptStatus.PENDING_MANUAL_GRADING);
            attempt.setGradingStatus(AttemptGradingStatus.PENDING_MANUAL);
        } else {
            attempt.setStatus(AttemptStatus.AUTO_GRADED);
            attempt.setGradingStatus(AttemptGradingStatus.AUTO_GRADED);
        }
        attemptRepository.save(attempt);
    }

    private GradingPolicy resolveGradingPolicy(ExamAttempt attempt) {
        if (attempt.getMode() == AttemptMode.EXAM_SESSION && attempt.getExamSessionId() != null) {
            ExamSession session = sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId());
            return session.getGradingPolicy() != null ? session.getGradingPolicy() : GradingPolicy.defaultPolicy();
        }
        if (attempt.getPracticeConfig() != null) {
            return attempt.getPracticeConfig().effectiveGradingPolicy();
        }
        return GradingPolicy.defaultPolicy();
    }

    private AttemptResultResponse buildResultResponse(ExamAttempt attempt, UserPrincipal actor, boolean throwIfHidden) {
        boolean isTeacherView = isAdmin(actor) || canTeacherManageAttempt(attempt, actor);
        ResultVisibilityPolicy policy = resolveVisibilityPolicy(attempt);
        ExamSession session = attempt.getExamSessionId() != null
                ? sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId())
                : null;

        boolean canViewResult = isTeacherView || isResultUnlocked(attempt, session, policy);
        if (!canViewResult) {
            if (throwIfHidden) {
                throw new AppException(ErrorCode.GRADING_RESULT_HIDDEN, "Results are not yet released for this exam session");
            }
            return new AttemptResultResponse(
                    attempt.getId(),
                    attempt.getNumericId(),
                    attempt.getMode(),
                    attempt.getExamId(),
                    attempt.getExamSessionId(),
                    attempt.getPaperSnapshot().title(),
                    attempt.getAttemptNumber(),
                    attempt.getStatus(),
                    attempt.getGradingStatus(),
                    attempt.getStartedAt(),
                    attempt.getSubmittedAt(),
                    attempt.getDurationSeconds(),
                    false,
                    null,
                    null,
                    null,
                    attempt.getMaxScore(),
                    List.of()
            );
        }

        boolean showScore = isTeacherView || policy.effectiveShowScore();
        boolean showCorrectness = isTeacherView || policy.effectiveShowCorrectness();
        boolean showCorrectAnswer = isTeacherView || policy.effectiveShowCorrectAnswer();
        boolean showSolution = isTeacherView || policy.effectiveShowSolution();

        List<AttemptAnswer> answers = answerRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.getId());
        Map<UUID, SnapshotQuestion> snapshotByQ = paperBuilder.flattenQuestions(attempt.getPaperSnapshot()).stream()
                .collect(Collectors.toMap(SnapshotQuestion::questionId, Function.identity()));

        Set<UUID> mediaIds = new LinkedHashSet<>();
        if (showSolution) {
            for (SnapshotQuestion sq : snapshotByQ.values()) {
                contentBlockService.collectFileIds(sq.solution(), mediaIds);
            }
        }
        for (AttemptAnswer ans : answers) {
            contentBlockService.collectFileIds(ans.getTeacherFeedback(), mediaIds);
        }
        Map<UUID, String> resolvedUrls = mediaIds.isEmpty() ? Map.of() : contentBlockService.resolveUrls(mediaIds);

        List<ResultAnswerItem> items = new ArrayList<>(answers.size());
        for (AttemptAnswer ans : answers) {
            SnapshotQuestion sq = snapshotByQ.get(ans.getQuestionId());
            List<ContentBlock> solution = (showSolution && sq != null && sq.solution() != null)
                    ? contentBlockService.enrichMediaUrls(sq.solution(), resolvedUrls)
                    : null;
            List<ContentBlock> feedback = ans.getTeacherFeedback() != null
                    ? contentBlockService.enrichMediaUrls(ans.getTeacherFeedback(), resolvedUrls)
                    : null;
            items.add(new ResultAnswerItem(
                    ans.getId(),
                    ans.getQuestionId(),
                    ans.getQuestionOrder(),
                    ans.getQuestionType(),
                    ans.getResponsePayload(),
                    ans.getAttachmentFileIds(),
                    ans.getMaxPoints(),
                    showScore ? ans.getFinalScore() : null,
                    showCorrectness ? ans.getCorrect() : null,
                    ans.getGradingStatus(),
                    (showCorrectAnswer && sq != null) ? sq.answerKey() : null,
                    solution,
                    feedback,
                    showScore ? ans.getRubricScores() : null
            ));
        }

        return new AttemptResultResponse(
                attempt.getId(),
                attempt.getNumericId(),
                attempt.getMode(),
                attempt.getExamId(),
                attempt.getExamSessionId(),
                attempt.getPaperSnapshot().title(),
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                attempt.getGradingStatus(),
                attempt.getStartedAt(),
                attempt.getSubmittedAt(),
                attempt.getDurationSeconds(),
                showScore,
                showScore ? attempt.getAutoScore() : null,
                showScore ? attempt.getManualScore() : null,
                showScore ? attempt.getTotalScore() : null,
                attempt.getMaxScore(),
                items
        );
    }

    private ResultVisibilityPolicy resolveVisibilityPolicy(ExamAttempt attempt) {
        if (attempt.getMode() == AttemptMode.PRACTICE) {
            return new ResultVisibilityPolicy(ResultVisibilityWhen.IMMEDIATELY, true, true, true, true);
        }
        if (attempt.getExamSessionId() != null) {
            ExamSession session = sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId());
            if (session.getResultVisibilityPolicy() != null) {
                return session.getResultVisibilityPolicy();
            }
        }
        return ResultVisibilityPolicy.defaultPolicy();
    }

    private boolean isResultUnlocked(ExamAttempt attempt, ExamSession session, ResultVisibilityPolicy policy) {
        if (attempt.getMode() == AttemptMode.PRACTICE) {
            return true;
        }
        ResultVisibilityWhen when = policy.effectiveWhen();
        return switch (when) {
            case IMMEDIATELY -> attempt.getStatus() != AttemptStatus.IN_PROGRESS;
            case AFTER_GRADED -> attempt.getStatus() == AttemptStatus.AUTO_GRADED
                    || attempt.getStatus() == AttemptStatus.GRADED
                    || attempt.getGradingStatus() == AttemptGradingStatus.PUBLISHED;
            case AFTER_SESSION_CLOSE -> session != null && (
                    session.getStatus() == ExamSessionStatus.CLOSED
                            || session.getStatus() == ExamSessionStatus.ARCHIVED
                            || (session.getCloseAt() != null && Instant.now().isAfter(session.getCloseAt()))
            );
            case MANUAL_PUBLISH -> attempt.getGradingStatus() == AttemptGradingStatus.PUBLISHED;
            case NEVER -> false;
        };
    }

    private boolean shouldHideScoreForStudentSummary(ExamAttempt attempt) {
        if (attempt.getMode() == AttemptMode.PRACTICE) {
            return false;
        }
        ResultVisibilityPolicy policy = resolveVisibilityPolicy(attempt);
        ExamSession session = attempt.getExamSessionId() != null
                ? sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId())
                : null;
        return !isResultUnlocked(attempt, session, policy) || !policy.effectiveShowScore();
    }

    private List<AttemptAnswer> initializeAnswerRows(ExamAttempt attempt) {
        List<SnapshotQuestion> questions = paperBuilder.flattenQuestions(attempt.getPaperSnapshot());
        List<AttemptAnswer> rows = new ArrayList<>(questions.size());
        for (SnapshotQuestion sq : questions) {
            rows.add(AttemptAnswer.builder()
                    .attemptId(attempt.getId())
                    .questionId(sq.questionId())
                    .questionOrder(sq.questionOrder())
                    .questionType(sq.type())
                    .topicId(sq.topicId())
                    .difficultyLevel(sq.difficultyLevel())
                    .maxPoints(sq.maxPoints())
                    .gradingStatus(AnswerGradingStatus.UNGRADED)
                    .build());
        }
        return answerRepository.saveAll(rows);
    }

    private Set<UUID> resolveRetryWrongFilter(UUID retryAttemptId, UserPrincipal actor) {
        if (retryAttemptId == null) {
            return null;
        }
        ExamAttempt previous = requireNonDeleted(retryAttemptId);
        if (!previous.getStudentId().equals(actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Cannot retry questions from another user's attempt");
        }
        Set<UUID> wrongIds = new LinkedHashSet<>();
        for (AttemptAnswer ans : answerRepository.findByAttemptIdOrderByQuestionOrderAsc(retryAttemptId)) {
            boolean notFullScore = ans.getFinalScore() == null || ans.getFinalScore().compareTo(ans.getMaxPoints()) < 0;
            if (Boolean.FALSE.equals(ans.getCorrect()) || notFullScore) {
                wrongIds.add(ans.getQuestionId());
            }
        }
        return wrongIds;
    }

    private boolean canPracticeExam(Exam exam, UUID lessonId, UserPrincipal actor) {
        if (isAdmin(actor) || exam.getOwnerId().equals(actor.getId())) {
            return true;
        }
        if (exam.getVisibility() == ContentVisibility.PUBLIC && exam.getStatus() == ExamStatus.PUBLISHED) {
            return true;
        }
        return practiceExamAccessHooks.stream()
                .anyMatch(hook -> hook.canStudentPracticeExam(exam.getId(), actor.getId(), lessonId));
    }

    private void assertInProgressAndWithinTime(ExamAttempt attempt) {
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new AppException(ErrorCode.ATTEMPT_INVALID_STATE, "Attempt is no longer IN_PROGRESS");
        }
        if (attempt.getExpiresAt() != null) {
            int grace = 0;
            if (attempt.getExamSessionId() != null) {
                grace = sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId()).getLateGraceSeconds();
            }
            if (Instant.now().isAfter(attempt.getExpiresAt().plusSeconds(grace))) {
                throw new AppException(ErrorCode.ATTEMPT_EXPIRED);
            }
        }
    }

    private void logEventInternal(UUID attemptId, AttemptEventType type, Map<String, Object> metadata, Instant when) {
        eventLogRepository.save(AttemptEventLog.builder()
                .attemptId(attemptId)
                .eventType(type)
                .metadata(metadata)
                .occurredAt(when)
                .build());
    }

    private ExamAttempt requireNonDeleted(UUID attemptId) {
        return attemptRepository.findByIdAndDeletedAtIsNull(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.ATTEMPT_NOT_FOUND));
    }

    private void assertOwner(ExamAttempt attempt, UserPrincipal actor) {
        if (!attempt.getStudentId().equals(actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not own this attempt");
        }
    }

    private void assertOwnerOrCanReadAll(ExamAttempt attempt, UserPrincipal actor) {
        if (attempt.getStudentId().equals(actor.getId()) || isAdmin(actor) || canTeacherManageAttempt(attempt, actor)) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this attempt");
    }

    private boolean canTeacherManageAttempt(ExamAttempt attempt, UserPrincipal actor) {
        if (attempt.getExamSessionId() == null) {
            return false;
        }
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(attempt.getExamSessionId());
        return sessionAccessProvider.isManager(session, actor);
    }

    private AttemptAutoGrader requireGrader() {
        AttemptAutoGrader grader = autoGraderProvider.getIfAvailable();
        if (grader == null) {
            throw new IllegalStateException("AttemptAutoGrader bean is not available");
        }
        return grader;
    }

    private boolean isAdmin(UserPrincipal actor) {
        return actor != null && actor.getRole() == UserRole.ADMIN;
    }
}
