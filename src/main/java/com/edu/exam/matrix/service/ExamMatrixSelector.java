package com.edu.exam.matrix.service;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.matrix.dto.MatrixBankSummaryResponse;
import com.edu.exam.matrix.dto.MatrixCellDefinition;
import com.edu.exam.matrix.dto.MatrixCellReportResponse;
import com.edu.exam.matrix.dto.MatrixSectionDefinition;
import com.edu.exam.matrix.entity.MatrixGroupDifficultyMode;
import com.edu.exam.matrix.entity.MatrixGroupMatchMode;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.GroupCandidate;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.SingleQuestionCandidate;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Thuật toán thuần (không phụ thuộc DB/HTTP) xử lý:
 * <ul>
 *   <li>Xác thực định nghĩa ma trận & tính toán thống kê {@code expected_*}.</li>
 *   <li>Most Constrained First (MCF) với {@code seed} xác định, tách biệt pool câu đơn và nhóm câu.</li>
 *   <li>Chống trùng cả {@code groupId} lẫn mọi {@code childQuestionId} xuyên suốt toàn đề.</li>
 *   <li>Sắp xếp ({@code shuffleItems} / {@code sortByDifficulty}) và đánh số {@code displayNumber} / {@code displayLabel}.</li>
 *   <li>Thống kê nhanh khả năng cung ứng ngân hàng ({@code bank-summary}).</li>
 * </ul>
 */
@Component
public class ExamMatrixSelector {

    public record ExpectedMatrixStats(
            int expectedSingleQuestions,
            int expectedGroupCount,
            int expectedTotalQuestionsMin,
            Integer expectedTotalQuestionsMax
    ) {
    }

    public record MatrixSelectionInput(
            String matrixSubject,
            String matrixGrade,
            List<MatrixSectionDefinition> sections,
            List<SingleQuestionCandidate> singleCandidates,
            List<GroupCandidate> groupCandidates,
            Map<UUID, Set<UUID>> allowedTopicIdsByRootTopicId,
            Map<UUID, TopicBriefResponse> topicsById,
            Set<UUID> excludeQuestionIds,
            Set<UUID> excludeGroupIds,
            long seed,
            MatrixShortagePolicy shortagePolicy,
            boolean throwOnStrictShortage
    ) {
    }

    public record SelectedItem(
            int orderIndex,
            int sectionIndex,
            int cellIndex,
            MatrixItemKind itemKind,
            String displayNumber,
            String displayLabel,
            BigDecimal pointsOverride,
            Integer sortDifficultyLevel,
            int questionCount,
            SingleQuestionCandidate singleQuestion,
            GroupCandidate questionGroup
    ) {
    }

    public record SelectedSection(
            int sectionIndex,
            MatrixSectionDefinition definition,
            List<SelectedItem> items
    ) {
    }

    public record MatrixSelectionResult(
            long seed,
            boolean feasible,
            int totalRequestedItems,
            int totalAllocatedItems,
            int totalShortageItems,
            int totalQuestions,
            List<String> warnings,
            List<MatrixCellReportResponse> cellReports,
            List<SelectedSection> sections
    ) {
    }

    private record CellTask(
            int sectionIndex,
            int cellIndex,
            MatrixCellDefinition cell,
            String topicFullPath,
            boolean topicMissing,
            List<SingleQuestionCandidate> matchingSingles,
            List<GroupCandidate> matchingGroups,
            int availableCount
    ) {
    }

    public void validateMatrixDefinition(List<MatrixSectionDefinition> sections) {
        if (sections == null || sections.isEmpty()) {
            throw new AppException(ErrorCode.EXAM_MATRIX_INVALID, "Matrix must contain at least one section");
        }
        for (int si = 0; si < sections.size(); si++) {
            MatrixSectionDefinition section = sections.get(si);
            if (section == null || section.cells() == null || section.cells().isEmpty()) {
                throw new AppException(
                        ErrorCode.EXAM_MATRIX_INVALID,
                        "Section #" + (si + 1) + " must contain at least one matrix cell"
                );
            }
            if (section.points() != null && section.points().signum() < 0) {
                throw new AppException(
                        ErrorCode.EXAM_MATRIX_INVALID,
                        "Section #" + (si + 1) + " points must not be negative"
                );
            }
            for (int ci = 0; ci < section.cells().size(); ci++) {
                MatrixCellDefinition cell = section.cells().get(ci);
                if (cell == null) {
                    throw new AppException(
                            ErrorCode.EXAM_MATRIX_INVALID,
                            "Section #" + (si + 1) + " cell #" + (ci + 1) + " must not be null"
                    );
                }
                if (cell.itemKind() == null) {
                    throw new AppException(
                            ErrorCode.EXAM_MATRIX_INVALID,
                            "Section #" + (si + 1) + " cell #" + (ci + 1) + " requires itemKind"
                    );
                }
                if (cell.count() == null || cell.count() < 1) {
                    throw new AppException(
                            ErrorCode.EXAM_MATRIX_INVALID,
                            "Section #" + (si + 1) + " cell #" + (ci + 1) + " count must be at least 1"
                    );
                }
                if (cell.pointsPerItem() != null && cell.pointsPerItem().signum() < 0) {
                    throw new AppException(
                            ErrorCode.EXAM_MATRIX_INVALID,
                            "Section #" + (si + 1) + " cell #" + (ci + 1) + " pointsPerItem must not be negative"
                    );
                }
                if (cell.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                    if (cell.minGroupSize() != null || cell.maxGroupSize() != null) {
                        throw new AppException(
                                ErrorCode.EXAM_MATRIX_INVALID,
                                "Section #" + (si + 1) + " cell #" + (ci + 1)
                                        + ": minGroupSize/maxGroupSize are only valid for QUESTION_GROUP"
                        );
                    }
                } else {
                    if (cell.minGroupSize() != null && cell.minGroupSize() < 1) {
                        throw new AppException(
                                ErrorCode.EXAM_MATRIX_INVALID,
                                "Section #" + (si + 1) + " cell #" + (ci + 1) + ": minGroupSize must be at least 1"
                        );
                    }
                    if (cell.maxGroupSize() != null && cell.maxGroupSize() < 1) {
                        throw new AppException(
                                ErrorCode.EXAM_MATRIX_INVALID,
                                "Section #" + (si + 1) + " cell #" + (ci + 1) + ": maxGroupSize must be at least 1"
                        );
                    }
                    if (cell.minGroupSize() != null
                            && cell.maxGroupSize() != null
                            && cell.minGroupSize() > cell.maxGroupSize()) {
                        throw new AppException(
                                ErrorCode.EXAM_MATRIX_INVALID,
                                "Section #" + (si + 1) + " cell #" + (ci + 1)
                                        + ": minGroupSize must be less than or equal to maxGroupSize"
                        );
                    }
                }
            }
        }
    }

    public ExpectedMatrixStats computeExpectedStats(List<MatrixSectionDefinition> sections) {
        int singleQuestions = 0;
        int groupCount = 0;
        int totalMin = 0;
        int totalMax = 0;
        boolean hasUnboundedGroup = false;

        for (MatrixSectionDefinition section : sections) {
            for (MatrixCellDefinition cell : section.cells()) {
                int count = cell.count();
                if (cell.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                    singleQuestions += count;
                    totalMin += count;
                    totalMax += count;
                } else {
                    groupCount += count;
                    int minSize = cell.minGroupSize() != null ? cell.minGroupSize() : 1;
                    totalMin += count * minSize;
                    if (cell.maxGroupSize() != null) {
                        totalMax += count * cell.maxGroupSize();
                    } else {
                        hasUnboundedGroup = true;
                    }
                }
            }
        }
        return new ExpectedMatrixStats(
                singleQuestions,
                groupCount,
                totalMin,
                hasUnboundedGroup ? null : totalMax
        );
    }

    public MatrixSelectionResult select(MatrixSelectionInput input) {
        validateMatrixDefinition(input.sections());

        List<String> warnings = new ArrayList<>();
        Set<UUID> usedQuestionIds = new LinkedHashSet<>();
        if (input.excludeQuestionIds() != null) {
            for (UUID id : input.excludeQuestionIds()) {
                if (id != null) {
                    usedQuestionIds.add(id);
                }
            }
        }
        Set<UUID> usedGroupIds = new LinkedHashSet<>();
        if (input.excludeGroupIds() != null) {
            for (UUID id : input.excludeGroupIds()) {
                if (id != null) {
                    usedGroupIds.add(id);
                }
            }
        }

        Map<UUID, TopicBriefResponse> topicsById = input.topicsById() != null ? input.topicsById() : Map.of();
        Map<UUID, Set<UUID>> allowedTopicMap = input.allowedTopicIdsByRootTopicId() != null
                ? input.allowedTopicIdsByRootTopicId()
                : Map.of();

        List<CellTask> tasks = new ArrayList<>();
        for (int si = 0; si < input.sections().size(); si++) {
            MatrixSectionDefinition section = input.sections().get(si);
            for (int ci = 0; ci < section.cells().size(); ci++) {
                MatrixCellDefinition cell = section.cells().get(ci);
                boolean topicMissing = cell.topicId() != null && !topicsById.containsKey(cell.topicId());
                String topicFullPath = (cell.topicId() != null && !topicMissing)
                        ? topicsById.get(cell.topicId()).fullPath()
                        : null;

                if (topicMissing) {
                    warnings.add(formatCellPrefix(si, ci, cell)
                            + ": Topic '" + cell.topicId() + "' no longer exists (soft-deleted); 0 candidates available");
                }

                Set<UUID> allowedTopicIds = null;
                if (cell.topicId() != null) {
                    if (topicMissing) {
                        allowedTopicIds = Set.of();
                    } else if (cell.effectiveIncludeSubTopics()) {
                        allowedTopicIds = allowedTopicMap.getOrDefault(cell.topicId(), Set.of(cell.topicId()));
                    } else {
                        allowedTopicIds = Set.of(cell.topicId());
                    }
                }

                Set<UUID> finalAllowedTopics = allowedTopicIds;
                List<SingleQuestionCandidate> matchingSingles = List.of();
                List<GroupCandidate> matchingGroups = List.of();
                int availableCount;

                if (topicMissing) {
                    availableCount = 0;
                } else if (cell.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                    matchingSingles = input.singleCandidates().stream()
                            .filter(q -> matchesSingleCell(q, cell, input.matrixSubject(), input.matrixGrade(), finalAllowedTopics))
                            .toList();
                    availableCount = matchingSingles.size();
                } else {
                    matchingGroups = input.groupCandidates().stream()
                            .filter(g -> matchesGroupCell(g, cell, input.matrixSubject(), input.matrixGrade(), finalAllowedTopics))
                            .toList();
                    availableCount = matchingGroups.size();
                }

                tasks.add(new CellTask(
                        si,
                        ci,
                        cell,
                        topicFullPath,
                        topicMissing,
                        matchingSingles,
                        matchingGroups,
                        availableCount
                ));
            }
        }

        // Sắp xếp Most Constrained First (ô hẹp/hiếm nhất chọn trước)
        List<CellTask> orderedTasks = new ArrayList<>(tasks);
        orderedTasks.sort(Comparator
                .comparingDouble((CellTask t) -> t.availableCount() / (double) t.cell().count())
                .thenComparingInt(CellTask::availableCount)
                .thenComparingInt(CellTask::sectionIndex)
                .thenComparingInt(CellTask::cellIndex));

        Random rng = new Random(input.seed());
        Map<String, MatrixCellReportResponse> reportByKey = new LinkedHashMap<>();
        Map<Integer, List<SelectedItem>> selectedBySection = new LinkedHashMap<>();
        for (int si = 0; si < input.sections().size(); si++) {
            selectedBySection.put(si, new ArrayList<>());
        }

        int totalRequested = 0;
        int totalAllocated = 0;
        int totalShortage = 0;
        List<String> strictShortageDetails = new ArrayList<>();

        for (CellTask task : orderedTasks) {
            MatrixCellDefinition cell = task.cell();
            int requested = cell.count();
            totalRequested += requested;

            int allocated = 0;
            int actualQuestionCount = 0;

            if (cell.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                List<SingleQuestionCandidate> pool = new ArrayList<>();
                for (SingleQuestionCandidate q : task.matchingSingles()) {
                    if (!usedQuestionIds.contains(q.id())) {
                        pool.add(q);
                    }
                }
                Collections.shuffle(pool, rng);

                int take = Math.min(requested, pool.size());
                for (int i = 0; i < take; i++) {
                    SingleQuestionCandidate picked = pool.get(i);
                    usedQuestionIds.add(picked.id());
                    allocated++;
                    actualQuestionCount++;
                    selectedBySection.get(task.sectionIndex()).add(new SelectedItem(
                            0,
                            task.sectionIndex(),
                            task.cellIndex(),
                            MatrixItemKind.SINGLE_QUESTION,
                            null,
                            null,
                            cell.pointsPerItem(),
                            picked.difficultyLevel(),
                            1,
                            picked,
                            null
                    ));
                }
            } else {
                List<GroupCandidate> pool = new ArrayList<>(task.matchingGroups());
                Collections.shuffle(pool, rng);

                for (GroupCandidate g : pool) {
                    if (allocated >= requested) {
                        break;
                    }
                    if (usedGroupIds.contains(g.id())) {
                        continue;
                    }
                    if (!Collections.disjoint(g.childQuestionIds(), usedQuestionIds)) {
                        continue;
                    }
                    usedGroupIds.add(g.id());
                    usedQuestionIds.addAll(g.childQuestionIds());
                    allocated++;
                    actualQuestionCount += g.childCount();
                    selectedBySection.get(task.sectionIndex()).add(new SelectedItem(
                            0,
                            task.sectionIndex(),
                            task.cellIndex(),
                            MatrixItemKind.QUESTION_GROUP,
                            null,
                            null,
                            cell.pointsPerItem(),
                            g.computedDifficultyLevel(),
                            g.childCount(),
                            null,
                            g
                    ));
                }
            }

            int shortage = requested - allocated;
            totalAllocated += allocated;
            totalShortage += shortage;

            if (shortage > 0) {
                String msg = formatCellPrefix(task.sectionIndex(), task.cellIndex(), cell)
                        + " requested=" + requested
                        + ", available=" + task.availableCount()
                        + ", allocated=" + allocated
                        + ", shortage=" + shortage;
                strictShortageDetails.add(msg);
                warnings.add("Shortage: " + msg);
            }

            QuestionDifficulty diff = cell.difficulty();
            MatrixCellReportResponse report = new MatrixCellReportResponse(
                    task.sectionIndex(),
                    task.cellIndex(),
                    cell.label(),
                    cell.itemKind(),
                    cell.topicId(),
                    task.topicFullPath(),
                    task.topicMissing(),
                    diff,
                    diff != null ? diff.getLevel() : null,
                    requested,
                    task.availableCount(),
                    allocated,
                    shortage,
                    actualQuestionCount
            );
            reportByKey.put(task.sectionIndex() + ":" + task.cellIndex(), report);
        }

        MatrixShortagePolicy policy = input.shortagePolicy() != null
                ? input.shortagePolicy()
                : MatrixShortagePolicy.STRICT;
        if (input.throwOnStrictShortage() && policy == MatrixShortagePolicy.STRICT && totalShortage > 0) {
            throw new AppException(
                    ErrorCode.EXAM_MATRIX_INSUFFICIENT_QUESTIONS,
                    "Insufficient questions/groups to satisfy exam matrix: " + String.join("; ", strictShortageDetails)
            );
        }

        // Trả báo cáo theo đúng thứ tự sectionIndex -> cellIndex
        List<MatrixCellReportResponse> orderedReports = new ArrayList<>(tasks.size());
        for (CellTask task : tasks) {
            orderedReports.add(reportByKey.get(task.sectionIndex() + ":" + task.cellIndex()));
        }

        // Sắp xếp lại từng section và đánh số displayNumber / displayLabel liên tục
        List<SelectedSection> selectedSections = new ArrayList<>(input.sections().size());
        int qNum = 1;
        int totalQuestions = 0;

        for (int si = 0; si < input.sections().size(); si++) {
            MatrixSectionDefinition sectionDef = input.sections().get(si);
            if (sectionDef.effectiveResetDisplayNumber()) {
                qNum = 1;
            }
            List<SelectedItem> rawItems = selectedBySection.getOrDefault(si, List.of());
            List<SelectedItem> arranged = arrangeSectionItems(rawItems, sectionDef, rng);

            List<SelectedItem> numbered = new ArrayList<>(arranged.size());
            for (int oi = 0; oi < arranged.size(); oi++) {
                SelectedItem item = arranged.get(oi);
                String displayNumber = null;
                String displayLabel = null;
                if (item.itemKind() == MatrixItemKind.SINGLE_QUESTION) {
                    displayNumber = String.valueOf(qNum);
                    qNum += 1;
                } else {
                    int k = item.questionCount();
                    displayLabel = k <= 1
                            ? "Câu " + qNum
                            : "Câu " + qNum + " - " + (qNum + k - 1);
                    qNum += k;
                }
                totalQuestions += item.questionCount();
                numbered.add(new SelectedItem(
                        oi,
                        item.sectionIndex(),
                        item.cellIndex(),
                        item.itemKind(),
                        displayNumber,
                        displayLabel,
                        item.pointsOverride(),
                        item.sortDifficultyLevel(),
                        item.questionCount(),
                        item.singleQuestion(),
                        item.questionGroup()
                ));
            }
            selectedSections.add(new SelectedSection(si, sectionDef, numbered));
        }

        return new MatrixSelectionResult(
                input.seed(),
                totalShortage == 0,
                totalRequested,
                totalAllocated,
                totalShortage,
                totalQuestions,
                Collections.unmodifiableList(warnings),
                Collections.unmodifiableList(orderedReports),
                Collections.unmodifiableList(selectedSections)
        );
    }

    public MatrixBankSummaryResponse buildBankSummary(
            List<SingleQuestionCandidate> singles,
            List<GroupCandidate> groups,
            String subject,
            String grade,
            Set<UUID> allowedTopicIds
    ) {
        String cleanSubject = trimLower(subject);
        String cleanGrade = trimLower(grade);

        long totalSingles = 0;
        Map<Integer, Long> singleByDiff = new TreeMap<>();
        long singleUnrated = 0;
        Map<QuestionType, Long> singleByType = new EnumMap<>(QuestionType.class);

        for (SingleQuestionCandidate q : singles) {
            if (!matchesCommonMetadata(q.topicId(), q.subject(), q.grade(), allowedTopicIds, cleanSubject, cleanGrade)) {
                continue;
            }
            totalSingles++;
            if (q.difficultyLevel() != null) {
                singleByDiff.merge(q.difficultyLevel(), 1L, Long::sum);
            } else {
                singleUnrated++;
            }
            singleByType.merge(q.type(), 1L, Long::sum);
        }

        long totalGroups = 0;
        Map<Integer, Long> groupsByDiff = new TreeMap<>();
        long groupsUnrated = 0;
        Map<Integer, Long> groupsBySize = new TreeMap<>();
        Map<QuestionType, Long> groupsByType = new EnumMap<>(QuestionType.class);

        for (GroupCandidate g : groups) {
            if (!matchesCommonMetadata(g.topicId(), g.subject(), g.grade(), allowedTopicIds, cleanSubject, cleanGrade)) {
                continue;
            }
            totalGroups++;
            if (g.computedDifficultyLevel() != null) {
                groupsByDiff.merge(g.computedDifficultyLevel(), 1L, Long::sum);
            } else {
                groupsUnrated++;
            }
            groupsBySize.merge(g.childCount(), 1L, Long::sum);
            for (QuestionType t : g.childQuestionTypes()) {
                groupsByType.merge(t, 1L, Long::sum);
            }
        }

        return new MatrixBankSummaryResponse(
                totalSingles,
                Collections.unmodifiableMap(singleByDiff),
                singleUnrated,
                Collections.unmodifiableMap(singleByType),
                totalGroups,
                Collections.unmodifiableMap(groupsByDiff),
                groupsUnrated,
                Collections.unmodifiableMap(groupsBySize),
                Collections.unmodifiableMap(groupsByType)
        );
    }

    private List<SelectedItem> arrangeSectionItems(
            List<SelectedItem> rawItems,
            MatrixSectionDefinition sectionDef,
            Random rng
    ) {
        // Bắt đầu từ đúng thứ tự cellIndex -> giữ thứ tự tương đối ổn định
        List<SelectedItem> items = new ArrayList<>(rawItems);
        items.sort(Comparator.comparingInt(SelectedItem::cellIndex));

        boolean shuffle = sectionDef.effectiveShuffleItems();
        boolean sortDiff = sectionDef.effectiveSortByDifficulty();

        if (!shuffle && !sortDiff) {
            return items;
        }
        if (shuffle && !sortDiff) {
            Collections.shuffle(items, rng);
            return items;
        }
        if (!shuffle) {
            items.sort(Comparator.comparingInt(
                    it -> it.sortDifficultyLevel() != null ? it.sortDifficultyLevel() : Integer.MAX_VALUE
            ));
            return items;
        }

        // Kết hợp cả sortByDifficulty + shuffleItems: xếp tăng dần độ khó, xáo trộn trong nội bộ từng mức (null xuống cuối)
        Map<Integer, List<SelectedItem>> buckets = new TreeMap<>();
        for (SelectedItem item : items) {
            int key = item.sortDifficultyLevel() != null ? item.sortDifficultyLevel() : Integer.MAX_VALUE;
            buckets.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
        }
        List<SelectedItem> result = new ArrayList<>(items.size());
        for (List<SelectedItem> bucket : buckets.values()) {
            Collections.shuffle(bucket, rng);
            result.addAll(bucket);
        }
        return result;
    }

    private boolean matchesSingleCell(
            SingleQuestionCandidate q,
            MatrixCellDefinition cell,
            String matrixSubject,
            String matrixGrade,
            Set<UUID> allowedTopicIds
    ) {
        String effectiveSubject = (cell.effectiveInheritMatrixFilters() && cell.topicId() == null)
                ? trimLower(matrixSubject)
                : null;
        String effectiveGrade = cell.effectiveInheritMatrixFilters() ? trimLower(matrixGrade) : null;

        if (!matchesCommonMetadata(q.topicId(), q.subject(), q.grade(), allowedTopicIds, effectiveSubject, effectiveGrade)) {
            return false;
        }
        if (cell.difficulty() != null) {
            if (q.difficultyLevel() == null || q.difficultyLevel() != cell.difficulty().getLevel()) {
                return false;
            }
        }
        if (cell.questionTypes() != null && !cell.questionTypes().isEmpty()) {
            if (!cell.questionTypes().contains(q.type())) {
                return false;
            }
        }
        if (cell.effectiveRequireAnswer() && !q.hasAnswer()) {
            return false;
        }
        if (cell.effectiveRequireSolution() && !q.hasSolution()) {
            return false;
        }
        return matchesAllTags(q.tagsLowerCase(), cell.tags());
    }

    private boolean matchesGroupCell(
            GroupCandidate g,
            MatrixCellDefinition cell,
            String matrixSubject,
            String matrixGrade,
            Set<UUID> allowedTopicIds
    ) {
        String effectiveSubject = (cell.effectiveInheritMatrixFilters() && cell.topicId() == null)
                ? trimLower(matrixSubject)
                : null;
        String effectiveGrade = cell.effectiveInheritMatrixFilters() ? trimLower(matrixGrade) : null;

        if (!matchesCommonMetadata(g.topicId(), g.subject(), g.grade(), allowedTopicIds, effectiveSubject, effectiveGrade)) {
            return false;
        }
        if (cell.minGroupSize() != null && g.childCount() < cell.minGroupSize()) {
            return false;
        }
        if (cell.maxGroupSize() != null && g.childCount() > cell.maxGroupSize()) {
            return false;
        }
        if (cell.questionTypes() != null && !cell.questionTypes().isEmpty()) {
            Set<QuestionType> allowedTypes = cell.questionTypes().stream().collect(Collectors.toSet());
            MatrixGroupMatchMode typeMode = cell.effectiveGroupTypeMatchMode();
            if (typeMode == MatrixGroupMatchMode.ALL_CHILDREN) {
                if (!allowedTypes.containsAll(g.childQuestionTypes())) {
                    return false;
                }
            } else {
                if (Collections.disjoint(allowedTypes, g.childQuestionTypes())) {
                    return false;
                }
            }
        }
        if (cell.difficulty() != null) {
            if (!matchesGroupDifficulty(g, cell.difficulty().getLevel(), cell.effectiveGroupDifficultyMatchMode())) {
                return false;
            }
        }
        if (cell.effectiveRequireAnswer() && !g.allChildrenHaveAnswer()) {
            return false;
        }
        if (cell.effectiveRequireSolution() && !g.allChildrenHaveSolution()) {
            return false;
        }
        return matchesAllTags(g.tagsLowerCase(), cell.tags());
    }

    private boolean matchesGroupDifficulty(GroupCandidate g, int targetLevel, MatrixGroupDifficultyMode mode) {
        List<Integer> levels = g.childDifficultyLevels();
        if (levels == null || levels.isEmpty()) {
            return false;
        }
        return switch (mode) {
            case AVERAGE_ROUNDED -> g.computedDifficultyLevel() != null && g.computedDifficultyLevel() == targetLevel;
            case MAJORITY_LEVEL -> {
                Map<Integer, Integer> dist = g.difficultyDistribution();
                if (dist == null || dist.isEmpty()) {
                    yield false;
                }
                int bestLevel = -1;
                int bestCount = -1;
                for (Map.Entry<Integer, Integer> entry : dist.entrySet()) {
                    int lvl = entry.getKey();
                    int cnt = entry.getValue();
                    // Hòa thì ưu tiên mức cao hơn
                    if (cnt > bestCount || (cnt == bestCount && lvl > bestLevel)) {
                        bestLevel = lvl;
                        bestCount = cnt;
                    }
                }
                yield bestLevel == targetLevel;
            }
            case MAX_LEVEL -> {
                int max = -1;
                for (Integer lvl : levels) {
                    if (lvl != null && lvl > max) {
                        max = lvl;
                    }
                }
                yield max == targetLevel;
            }
            case ALL_CHILDREN -> {
                for (Integer lvl : levels) {
                    if (lvl == null || lvl != targetLevel) {
                        yield false;
                    }
                }
                yield true;
            }
            case CONTAINS_ANY -> {
                for (Integer lvl : levels) {
                    if (lvl != null && lvl == targetLevel) {
                        yield true;
                    }
                }
                yield false;
            }
        };
    }

    private boolean matchesCommonMetadata(
            UUID itemTopicId,
            String itemSubject,
            String itemGrade,
            Set<UUID> allowedTopicIds,
            String requiredSubjectLower,
            String requiredGradeLower
    ) {
        if (allowedTopicIds != null) {
            if (itemTopicId == null || !allowedTopicIds.contains(itemTopicId)) {
                return false;
            }
        }
        if (requiredSubjectLower != null) {
            String candidateSubject = trimLower(itemSubject);
            if (candidateSubject == null || !candidateSubject.equals(requiredSubjectLower)) {
                return false;
            }
        }
        if (requiredGradeLower != null) {
            String candidateGrade = trimLower(itemGrade);
            if (candidateGrade == null || !candidateGrade.equals(requiredGradeLower)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesAllTags(Set<String> candidateTagsLower, List<String> requiredTags) {
        if (requiredTags == null || requiredTags.isEmpty()) {
            return true;
        }
        if (candidateTagsLower == null || candidateTagsLower.isEmpty()) {
            return false;
        }
        for (String tag : requiredTags) {
            String normalized = trimLower(tag);
            if (normalized != null && !candidateTagsLower.contains(normalized)) {
                return false;
            }
        }
        return true;
    }

    private static String trimLower(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static String formatCellPrefix(int sectionIndex, int cellIndex, MatrixCellDefinition cell) {
        String name = (cell.label() != null && !cell.label().isBlank()) ? " '" + cell.label().trim() + "'" : "";
        return "Section #" + (sectionIndex + 1) + " Cell #" + (cellIndex + 1) + name;
    }
}
