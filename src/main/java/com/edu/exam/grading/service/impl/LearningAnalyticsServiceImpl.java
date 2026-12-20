package com.edu.exam.grading.service.impl;

import com.edu.exam.attempt.entity.AttemptStatus;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.attempt.repository.AttemptAnswerRepository;
import com.edu.exam.attempt.repository.AttemptAnswerRepository.DifficultyStatsProjection;
import com.edu.exam.attempt.repository.AttemptAnswerRepository.QuestionItemAnalysisProjection;
import com.edu.exam.attempt.repository.AttemptAnswerRepository.TopicStatsProjection;
import com.edu.exam.attempt.repository.ExamAttemptRepository;
import com.edu.exam.attempt.service.AttemptPaperBuilder;
import com.edu.exam.classroom.service.ClassroomMembershipProvider;
import com.edu.exam.examsession.entity.ExamSession;
import com.edu.exam.examsession.entity.ScoreAggregationPolicy;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.service.ExamSessionAccessProvider;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.grading.dto.ClassroomGradebookResponse;
import com.edu.exam.grading.dto.ClassroomGradebookResponse.SessionColumn;
import com.edu.exam.grading.dto.ClassroomGradebookResponse.StudentGradeRow;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse.QuestionItemStat;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse.ScoreBucket;
import com.edu.exam.grading.dto.ScoreboardResponse;
import com.edu.exam.grading.dto.ScoreboardResponse.ScoreboardRow;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse.DifficultyAccuracyItem;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse.RecentAttemptPoint;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse.TopicAccuracyItem;
import com.edu.exam.grading.service.LearningAnalyticsService;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai bảng điểm kỳ thi, thống kê cá nhân học sinh (theo Topic / Độ khó),
 * phân tích độ khó câu hỏi (Item Analysis) và bảng điểm tổng hợp lớp học (Gradebook).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LearningAnalyticsServiceImpl implements LearningAnalyticsService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final List<AttemptStatus> COMPLETED_STATUSES = List.of(
            AttemptStatus.AUTO_GRADED,
            AttemptStatus.GRADED
    );

    private final ExamSessionAccessProvider sessionAccessProvider;
    private final ClassroomMembershipProvider classroomMembershipProvider;
    private final ExamAttemptRepository attemptRepository;
    private final AttemptAnswerRepository answerRepository;
    private final TopicService topicService;
    private final UserRepository userRepository;
    private final AttemptPaperBuilder paperBuilder;

    @Override
    public ScoreboardResponse getScoreboard(UUID sessionId, UserPrincipal actor) {
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(sessionId);
        if (!sessionAccessProvider.isManager(session, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this scoreboard");
        }

        List<ExamAttempt> attempts = attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS && a.getStatus() != AttemptStatus.CANCELLED)
                .toList();

        BigDecimal maxScore = resolveSessionMaxScore(session, attempts);
        if (attempts.isEmpty()) {
            return new ScoreboardResponse(
                    session.getId(), session.getTitle(), session.getScoreAggregation(), maxScore, 0, List.of()
            );
        }

        Map<UUID, List<ExamAttempt>> byStudent = attempts.stream()
                .collect(Collectors.groupingBy(ExamAttempt::getStudentId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, User> usersById = loadUsers(byStudent.keySet());

        List<ScoreboardRow> rows = new ArrayList<>(byStudent.size());
        for (Map.Entry<UUID, List<ExamAttempt>> entry : byStudent.entrySet()) {
            UUID studentId = entry.getKey();
            List<ExamAttempt> studentAttempts = entry.getValue();
            ExamAttempt latest = studentAttempts.stream()
                    .max(Comparator.comparing(ExamAttempt::getSubmittedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparingInt(ExamAttempt::getAttemptNumber))
                    .orElse(studentAttempts.getFirst());

            User user = usersById.get(studentId);
            BigDecimal aggregated = aggregateScores(studentAttempts, session.getScoreAggregation());

            rows.add(new ScoreboardRow(
                    studentId,
                    user != null ? user.getUsername() : null,
                    user != null ? user.getFullName() : null,
                    user != null ? user.getEmail() : null,
                    studentAttempts.size(),
                    aggregated,
                    latest.getStatus(),
                    latest.getGradingStatus(),
                    latest.getSubmittedAt()
            ));
        }

        rows.sort(Comparator.comparing(ScoreboardRow::aggregatedScore, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ScoreboardRow::lastSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder())));

        return new ScoreboardResponse(
                session.getId(),
                session.getTitle(),
                session.getScoreAggregation(),
                maxScore,
                rows.size(),
                rows
        );
    }

    @Override
    public StudentAnalyticsSummaryResponse getMySummary(UserPrincipal actor) {
        UUID studentId = actor.getId();

        List<TopicStatsProjection> topicRows = answerRepository.aggregateByTopicForStudent(studentId);
        Set<UUID> topicIds = topicRows.stream()
                .map(TopicStatsProjection::getTopicId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, TopicBriefResponse> topicBriefs = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        List<TopicAccuracyItem> byTopic = topicRows.stream()
                .map(row -> {
                    TopicBriefResponse brief = topicBriefs.get(row.getTopicId());
                    long total = row.getTotalCount();
                    long correct = row.getCorrectCount();
                    return new TopicAccuracyItem(
                            row.getTopicId(),
                            brief != null ? brief.name() : null,
                            brief != null ? brief.fullPath() : null,
                            total,
                            correct,
                            percent(correct, total)
                    );
                })
                .sorted(Comparator.comparingDouble(TopicAccuracyItem::accuracyPercent))
                .toList();

        List<DifficultyStatsProjection> diffRows = answerRepository.aggregateByDifficultyForStudent(studentId);
        List<DifficultyAccuracyItem> byDifficulty = diffRows.stream()
                .map(row -> {
                    int level = row.getDifficultyLevel();
                    long total = row.getTotalCount();
                    long correct = row.getCorrectCount();
                    return new DifficultyAccuracyItem(
                            level,
                            resolveDifficultyLabel(level),
                            total,
                            correct,
                            percent(correct, total)
                    );
                })
                .sorted(Comparator.comparingInt(DifficultyAccuracyItem::difficultyLevel))
                .toList();

        List<ExamAttempt> completedAttempts = attemptRepository
                .findByStudentIdAndDeletedAtIsNullAndStatusInOrderBySubmittedAtDesc(
                        studentId, COMPLETED_STATUSES, Pageable.unpaged()
                );

        BigDecimal avgPercent = ZERO;
        if (!completedAttempts.isEmpty()) {
            BigDecimal sumPct = BigDecimal.ZERO;
            int counted = 0;
            for (ExamAttempt a : completedAttempts) {
                if (a.getTotalScore() != null && a.getMaxScore() != null && a.getMaxScore().compareTo(BigDecimal.ZERO) > 0) {
                    sumPct = sumPct.add(a.getTotalScore().multiply(HUNDRED).divide(a.getMaxScore(), 4, RoundingMode.HALF_UP));
                    counted++;
                }
            }
            if (counted > 0) {
                avgPercent = sumPct.divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP);
            }
        }

        List<RecentAttemptPoint> recentTrend = completedAttempts.stream()
                .limit(10)
                .map(a -> {
                    double pct = 0.0;
                    if (a.getTotalScore() != null && a.getMaxScore() != null && a.getMaxScore().compareTo(BigDecimal.ZERO) > 0) {
                        pct = a.getTotalScore().multiply(HUNDRED)
                                .divide(a.getMaxScore(), 2, RoundingMode.HALF_UP)
                                .doubleValue();
                    }
                    String title = a.getPaperSnapshot() != null ? a.getPaperSnapshot().title() : null;
                    return new RecentAttemptPoint(
                            a.getId(), title, a.getTotalScore(), a.getMaxScore(), pct, a.getSubmittedAt()
                    );
                })
                .toList();

        return new StudentAnalyticsSummaryResponse(
                studentId,
                completedAttempts.size(),
                avgPercent,
                byTopic,
                byDifficulty,
                recentTrend
        );
    }

    @Override
    public ExamSessionAnalyticsResponse getExamSessionAnalytics(UUID sessionId, UserPrincipal actor) {
        ExamSession session = sessionAccessProvider.requireNonDeletedSession(sessionId);
        if (!sessionAccessProvider.isManager(session, actor)) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view analytics for this exam session");
        }

        List<ExamAttempt> submitted = attemptRepository.findByExamSessionIdAndDeletedAtIsNullOrderBySubmittedAtDesc(sessionId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS && a.getStatus() != AttemptStatus.CANCELLED)
                .toList();

        BigDecimal maxPossibleScore = resolveSessionMaxScore(session, submitted);
        List<ExamAttempt> graded = submitted.stream()
                .filter(a -> COMPLETED_STATUSES.contains(a.getStatus()) && a.getTotalScore() != null)
                .toList();

        List<BigDecimal> sortedScores = graded.stream()
                .map(ExamAttempt::getTotalScore)
                .sorted()
                .toList();

        BigDecimal minScore = sortedScores.isEmpty() ? ZERO : scale(sortedScores.getFirst());
        BigDecimal maxScore = sortedScores.isEmpty() ? ZERO : scale(sortedScores.getLast());
        BigDecimal averageScore = ZERO;
        BigDecimal medianScore = ZERO;
        if (!sortedScores.isEmpty()) {
            BigDecimal sum = sortedScores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            averageScore = sum.divide(BigDecimal.valueOf(sortedScores.size()), 2, RoundingMode.HALF_UP);
            int n = sortedScores.size();
            medianScore = (n % 2 == 1)
                    ? scale(sortedScores.get(n / 2))
                    : sortedScores.get(n / 2 - 1).add(sortedScores.get(n / 2))
                            .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        }

        long[] buckets = new long[5];
        for (ExamAttempt a : graded) {
            BigDecimal denom = (a.getMaxScore() != null && a.getMaxScore().compareTo(BigDecimal.ZERO) > 0)
                    ? a.getMaxScore()
                    : maxPossibleScore;
            double pct = denom.compareTo(BigDecimal.ZERO) > 0
                    ? a.getTotalScore().multiply(HUNDRED).divide(denom, 4, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            if (pct < 20.0) {
                buckets[0]++;
            } else if (pct < 40.0) {
                buckets[1]++;
            } else if (pct < 60.0) {
                buckets[2]++;
            } else if (pct < 80.0) {
                buckets[3]++;
            } else {
                buckets[4]++;
            }
        }
        List<ScoreBucket> histogram = List.of(
                new ScoreBucket("0-20%", buckets[0]),
                new ScoreBucket("20-40%", buckets[1]),
                new ScoreBucket("40-60%", buckets[2]),
                new ScoreBucket("60-80%", buckets[3]),
                new ScoreBucket("80-100%", buckets[4])
        );

        List<QuestionItemStat> itemAnalysis = List.of();
        if (!submitted.isEmpty()) {
            List<UUID> attemptIds = submitted.stream().map(ExamAttempt::getId).toList();
            List<QuestionItemAnalysisProjection> projections = answerRepository.aggregateItemAnalysis(attemptIds);
            Map<UUID, SnapshotQuestion> questionsById = session.getExamSnapshot() != null
                    ? paperBuilder.flattenQuestions(session.getExamSnapshot()).stream()
                            .collect(Collectors.toMap(SnapshotQuestion::questionId, Function.identity(), (a, b) -> a))
                    : Map.of();

            itemAnalysis = projections.stream()
                    .map(p -> {
                        SnapshotQuestion q = questionsById.get(p.getQuestionId());
                        long total = p.getTotalCount();
                        return new QuestionItemStat(
                                p.getQuestionId(),
                                q != null ? q.questionOrder() : 0,
                                q != null ? q.type() : null,
                                q != null ? q.topicId() : null,
                                q != null ? q.difficultyLevel() : null,
                                q != null ? q.maxPoints() : null,
                                total,
                                p.getCorrectCount(),
                                p.getBlankCount(),
                                percent(p.getCorrectCount(), total),
                                percent(p.getBlankCount(), total),
                                p.getAvgScore() != null ? scale(p.getAvgScore()) : null
                        );
                    })
                    .sorted(Comparator.comparingInt(QuestionItemStat::questionOrder))
                    .toList();
        }

        return new ExamSessionAnalyticsResponse(
                session.getId(),
                session.getTitle(),
                submitted.size(),
                graded.size(),
                maxPossibleScore,
                minScore,
                maxScore,
                averageScore,
                medianScore,
                histogram,
                itemAnalysis
        );
    }

    @Override
    public ClassroomGradebookResponse getClassroomGradebook(UUID classroomId, UserPrincipal actor) {
        if (actor.getRole() != UserRole.ADMIN && !classroomMembershipProvider.isTeacherOrOwner(classroomId, actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this classroom gradebook");
        }

        List<ExamSession> sessions = sessionAccessProvider.findSessionsByClassroom(classroomId);
        List<SessionColumn> columns = sessions.stream()
                .map(s -> new SessionColumn(
                        s.getId(),
                        s.getNumericId(),
                        s.getTitle(),
                        resolveSessionMaxScore(s, List.of()),
                        s.getScoreAggregation()
                ))
                .toList();

        List<UUID> studentIds = classroomMembershipProvider.findActiveStudentIds(classroomId);
        if (studentIds.isEmpty()) {
            return new ClassroomGradebookResponse(classroomId, columns, List.of());
        }

        Map<UUID, User> usersById = loadUsers(Set.copyOf(studentIds));
        Map<UUID, ExamSession> sessionsById = sessions.stream()
                .collect(Collectors.toMap(ExamSession::getId, Function.identity()));

        Map<UUID, Map<UUID, List<ExamAttempt>>> attemptsByStudentAndSession = new HashMap<>();
        if (!sessions.isEmpty()) {
            List<ExamAttempt> allAttempts = attemptRepository.findByExamSessionIdInAndDeletedAtIsNull(sessionsById.keySet());
            for (ExamAttempt a : allAttempts) {
                if (a.getStatus() == AttemptStatus.IN_PROGRESS || a.getStatus() == AttemptStatus.CANCELLED) {
                    continue;
                }
                attemptsByStudentAndSession
                        .computeIfAbsent(a.getStudentId(), ignored -> new HashMap<>())
                        .computeIfAbsent(a.getExamSessionId(), ignored -> new ArrayList<>())
                        .add(a);
            }
        }

        List<StudentGradeRow> rows = new ArrayList<>(studentIds.size());
        for (UUID studentId : studentIds) {
            User user = usersById.get(studentId);
            Map<UUID, List<ExamAttempt>> perSession = attemptsByStudentAndSession.getOrDefault(studentId, Map.of());
            Map<UUID, BigDecimal> scoresBySessionId = new LinkedHashMap<>();
            BigDecimal sumPct = BigDecimal.ZERO;
            int counted = 0;

            for (SessionColumn col : columns) {
                List<ExamAttempt> sAttempts = perSession.get(col.examSessionId());
                if (sAttempts == null || sAttempts.isEmpty()) {
                    continue;
                }
                BigDecimal aggregated = aggregateScores(sAttempts, col.scoreAggregation());
                if (aggregated != null) {
                    scoresBySessionId.put(col.examSessionId(), aggregated);
                    if (col.maxScore() != null && col.maxScore().compareTo(BigDecimal.ZERO) > 0) {
                        sumPct = sumPct.add(aggregated.multiply(HUNDRED).divide(col.maxScore(), 4, RoundingMode.HALF_UP));
                        counted++;
                    }
                }
            }

            BigDecimal avgPct = counted > 0
                    ? sumPct.divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP)
                    : null;

            rows.add(new StudentGradeRow(
                    studentId,
                    user != null ? user.getUsername() : null,
                    user != null ? user.getFullName() : null,
                    user != null ? user.getEmail() : null,
                    scoresBySessionId,
                    avgPct
            ));
        }

        rows.sort(Comparator.comparing(StudentGradeRow::averagePercent, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(r -> r.fullName() != null ? r.fullName() : "", String.CASE_INSENSITIVE_ORDER));

        return new ClassroomGradebookResponse(classroomId, columns, rows);
    }

    private BigDecimal aggregateScores(List<ExamAttempt> attempts, ScoreAggregationPolicy policy) {
        List<ExamAttempt> scored = attempts.stream()
                .filter(a -> a.getTotalScore() != null)
                .toList();
        if (scored.isEmpty()) {
            return null;
        }
        ScoreAggregationPolicy effective = policy != null ? policy : ScoreAggregationPolicy.HIGHEST;
        return switch (effective) {
            case HIGHEST -> scored.stream()
                    .map(ExamAttempt::getTotalScore)
                    .max(BigDecimal::compareTo)
                    .map(this::scale)
                    .orElse(null);
            case LATEST -> scored.stream()
                    .max(Comparator.comparing(ExamAttempt::getSubmittedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparingInt(ExamAttempt::getAttemptNumber))
                    .map(ExamAttempt::getTotalScore)
                    .map(this::scale)
                    .orElse(null);
            case FIRST -> scored.stream()
                    .min(Comparator.comparing(ExamAttempt::getSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparingInt(ExamAttempt::getAttemptNumber))
                    .map(ExamAttempt::getTotalScore)
                    .map(this::scale)
                    .orElse(null);
            case AVERAGE -> {
                BigDecimal sum = scored.stream()
                        .map(ExamAttempt::getTotalScore)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                yield sum.divide(BigDecimal.valueOf(scored.size()), 2, RoundingMode.HALF_UP);
            }
        };
    }

    private BigDecimal resolveSessionMaxScore(ExamSession session, List<ExamAttempt> attempts) {
        if (session.getExamSnapshot() != null && session.getExamSnapshot().totalPoints() != null) {
            return scale(session.getExamSnapshot().totalPoints());
        }
        return attempts.stream()
                .map(ExamAttempt::getMaxScore)
                .filter(Objects::nonNull)
                .findFirst()
                .map(this::scale)
                .orElse(ZERO);
    }

    private String resolveDifficultyLabel(int level) {
        if (level >= 1 && level <= 4) {
            return QuestionDifficulty.fromLevel(level).getLabel();
        }
        return "Mức độ " + level;
    }

    private Map<UUID, User> loadUsers(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private double percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(numerator)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private BigDecimal scale(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP);
    }
}
