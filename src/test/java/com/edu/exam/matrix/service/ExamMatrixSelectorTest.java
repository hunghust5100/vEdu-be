package com.edu.exam.matrix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.matrix.dto.MatrixBankSummaryResponse;
import com.edu.exam.matrix.dto.MatrixCellDefinition;
import com.edu.exam.matrix.dto.MatrixSectionDefinition;
import com.edu.exam.matrix.entity.MatrixGroupDifficultyMode;
import com.edu.exam.matrix.entity.MatrixGroupMatchMode;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.GroupCandidate;
import com.edu.exam.matrix.repository.MatrixCandidateQueryRepository.SingleQuestionCandidate;
import com.edu.exam.matrix.service.ExamMatrixSelector.ExpectedMatrixStats;
import com.edu.exam.matrix.service.ExamMatrixSelector.MatrixSelectionInput;
import com.edu.exam.matrix.service.ExamMatrixSelector.MatrixSelectionResult;
import com.edu.exam.matrix.service.ExamMatrixSelector.SelectedItem;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExamMatrixSelectorTest {

    private final ExamMatrixSelector selector = new ExamMatrixSelector();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID parentTopic = UUID.randomUUID();
    private final UUID childTopic = UUID.randomUUID();

    @Test
    void validateMatrixDefinition_rejectsInvalidGroupSizeAndSingleWithGroupSize() {
        MatrixCellDefinition singleWithMin = new MatrixCellDefinition(
                MatrixItemKind.SINGLE_QUESTION, 1, null, true, true, null,
                null, null, false, false, 2, null, null, null, null, null
        );
        assertThatThrownBy(() -> selector.validateMatrixDefinition(
                List.of(section(false, false, false, List.of(singleWithMin)))
        )).isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXAM_MATRIX_INVALID);

        MatrixCellDefinition reversedBounds = new MatrixCellDefinition(
                MatrixItemKind.QUESTION_GROUP, 1, null, true, true, null,
                null, null, false, false, 5, 3, null, null, null, null
        );
        assertThatThrownBy(() -> selector.validateMatrixDefinition(
                List.of(section(false, false, false, List.of(reversedBounds)))
        )).isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXAM_MATRIX_INVALID);
    }

    @Test
    void computeExpectedStats_handlesBoundedAndUnboundedGroups() {
        MatrixCellDefinition c1 = singleCell(5, null, null, null);
        MatrixCellDefinition c2 = groupCell(2, null, null, 4, 5, null, null);
        ExpectedMatrixStats bounded = selector.computeExpectedStats(List.of(section(false, false, false, List.of(c1, c2))));
        assertThat(bounded.expectedSingleQuestions()).isEqualTo(5);
        assertThat(bounded.expectedGroupCount()).isEqualTo(2);
        assertThat(bounded.expectedTotalQuestionsMin()).isEqualTo(13);
        assertThat(bounded.expectedTotalQuestionsMax()).isEqualTo(15);

        MatrixCellDefinition c3 = groupCell(1, null, null, 3, null, null, null);
        ExpectedMatrixStats unbounded = selector.computeExpectedStats(List.of(section(false, false, false, List.of(c1, c3))));
        assertThat(unbounded.expectedTotalQuestionsMin()).isEqualTo(8);
        assertThat(unbounded.expectedTotalQuestionsMax()).isNull();
    }

    @Test
    void select_mostConstrainedFirstPreventsOverlapStarvationAndDetectsShortage() {
        SingleQuestionCandidate q1 = single(1L, childTopic, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of());
        SingleQuestionCandidate q2 = single(2L, parentTopic, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of());

        // Ô 1 xin parentTopic (gồm cả childTopic -> available=2), Ô 2 xin riêng childTopic (available=1)
        MatrixCellDefinition parentCell = singleCell(1, parentTopic, QuestionDifficulty.RECOGNITION, List.of(QuestionType.SINGLE_CHOICE));
        MatrixCellDefinition childCell = singleCell(1, childTopic, QuestionDifficulty.RECOGNITION, List.of(QuestionType.SINGLE_CHOICE));

        Map<UUID, TopicBriefResponse> topics = Map.of(
                parentTopic, topicBrief(parentTopic, "Đại số"),
                childTopic, topicBrief(childTopic, "Đại số / Hàm số")
        );
        Map<UUID, Set<UUID>> descendants = Map.of(
                parentTopic, Set.of(parentTopic, childTopic),
                childTopic, Set.of(childTopic)
        );

        MatrixSelectionResult result = selector.select(new MatrixSelectionInput(
                "Toán", "12",
                List.of(section(false, false, false, List.of(parentCell, childCell))),
                List.of(q1, q2),
                List.of(),
                descendants,
                topics,
                Set.of(), Set.of(),
                42L,
                MatrixShortagePolicy.STRICT,
                true
        ));

        assertThat(result.feasible()).isTrue();
        assertThat(result.totalAllocatedItems()).isEqualTo(2);
        List<UUID> pickedIds = result.sections().get(0).items().stream()
                .map(it -> it.singleQuestion().id())
                .toList();
        assertThat(pickedIds).containsExactlyInAnyOrder(q1.id(), q2.id());
    }

    @Test
    void select_overlappingCellsReportAvailableEnoughButNotFeasible() {
        SingleQuestionCandidate q1 = single(1L, parentTopic, "Toán", "12", 2, QuestionType.SINGLE_CHOICE, Set.of());
        SingleQuestionCandidate q2 = single(2L, parentTopic, "Toán", "12", 2, QuestionType.SINGLE_CHOICE, Set.of());
        SingleQuestionCandidate q3 = single(3L, parentTopic, "Toán", "12", 2, QuestionType.SINGLE_CHOICE, Set.of());

        MatrixCellDefinition cellA = singleCell(2, parentTopic, QuestionDifficulty.COMPREHENSION, null);
        MatrixCellDefinition cellB = singleCell(2, parentTopic, QuestionDifficulty.COMPREHENSION, null);

        Map<UUID, TopicBriefResponse> topics = Map.of(parentTopic, topicBrief(parentTopic, "Hình học"));
        Map<UUID, Set<UUID>> descendants = Map.of(parentTopic, Set.of(parentTopic));

        MatrixSelectionResult availability = selector.select(new MatrixSelectionInput(
                "Toán", "12",
                List.of(section(false, false, false, List.of(cellA, cellB))),
                List.of(q1, q2, q3),
                List.of(),
                descendants, topics, Set.of(), Set.of(), 99L,
                MatrixShortagePolicy.BEST_EFFORT,
                false
        ));

        assertThat(availability.feasible()).isFalse();
        assertThat(availability.cellReports().get(0).availableCount()).isEqualTo(3);
        assertThat(availability.cellReports().get(1).availableCount()).isEqualTo(3);
        assertThat(availability.totalAllocatedItems()).isEqualTo(3);
        assertThat(availability.totalShortageItems()).isEqualTo(1);
    }

    @Test
    void select_groupsExcludeSharedChildQuestionIdsAndSupportAllFiveDifficultyModes() {
        UUID sharedChild = UUID.randomUUID();
        GroupCandidate g1 = group(1L, parentTopic, "Anh", "12",
                List.of(sharedChild, UUID.randomUUID(), UUID.randomUUID()),
                Set.of(QuestionType.SINGLE_CHOICE),
                List.of(1, 2, 2), true, true, Set.of("reading"));
        GroupCandidate g2 = group(2L, parentTopic, "Anh", "12",
                List.of(sharedChild, UUID.randomUUID()),
                Set.of(QuestionType.SINGLE_CHOICE),
                List.of(2, 3), true, false, Set.of("reading"));
        GroupCandidate g3 = group(3L, parentTopic, "Anh", "12",
                List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                Set.of(QuestionType.SINGLE_CHOICE, QuestionType.SHORT_ANSWER),
                List.of(2, 2, 2), true, true, Set.of("reading", "cloze"));

        Map<UUID, TopicBriefResponse> topics = Map.of(parentTopic, topicBrief(parentTopic, "Reading"));
        Map<UUID, Set<UUID>> descendants = Map.of(parentTopic, Set.of(parentTopic));

        // 2 nhóm dùng chung sharedChild: xin 2 nhóm AVERAGE_ROUNDED=2 chỉ lấy được tối đa 2 (1 trong {g1,g2} + g3)
        MatrixCellDefinition avgCell = groupCell(3, parentTopic, QuestionDifficulty.COMPREHENSION, 2, 4,
                MatrixGroupMatchMode.CONTAINS_ANY, MatrixGroupDifficultyMode.AVERAGE_ROUNDED);
        MatrixSelectionResult avgRes = selector.select(new MatrixSelectionInput(
                "Anh", "12",
                List.of(section(false, false, false, List.of(avgCell))),
                List.of(), List.of(g1, g2, g3),
                descendants, topics, Set.of(), Set.of(), 7L,
                MatrixShortagePolicy.BEST_EFFORT, false
        ));
        assertThat(avgRes.totalAllocatedItems()).isEqualTo(2);
        List<UUID> pickedGroupIds = avgRes.sections().get(0).items().stream()
                .map(it -> it.questionGroup().id())
                .toList();
        assertThat(pickedGroupIds).contains(g3.id());
        assertThat(pickedGroupIds.contains(g1.id()) && pickedGroupIds.contains(g2.id())).isFalse();

        // MAJORITY_LEVEL=2: g1(1,2,2), g2(2,3 -> tie prefers higher 3!), g3(2,2,2) => matches g1 & g3
        assertThat(countGroupMatches(List.of(g1, g2, g3), QuestionDifficulty.COMPREHENSION,
                MatrixGroupDifficultyMode.MAJORITY_LEVEL, null, MatrixGroupMatchMode.CONTAINS_ANY)).isEqualTo(2);
        assertThat(countGroupMatches(List.of(g1, g2, g3), QuestionDifficulty.APPLICATION,
                MatrixGroupDifficultyMode.MAJORITY_LEVEL, null, MatrixGroupMatchMode.CONTAINS_ANY)).isEqualTo(1);

        // MAX_LEVEL=3 => only g2
        assertThat(countGroupMatches(List.of(g1, g2, g3), QuestionDifficulty.APPLICATION,
                MatrixGroupDifficultyMode.MAX_LEVEL, null, MatrixGroupMatchMode.CONTAINS_ANY)).isEqualTo(1);

        // ALL_CHILDREN=2 => only g3
        assertThat(countGroupMatches(List.of(g1, g2, g3), QuestionDifficulty.COMPREHENSION,
                MatrixGroupDifficultyMode.ALL_CHILDREN, null, MatrixGroupMatchMode.CONTAINS_ANY)).isEqualTo(1);

        // CONTAINS_ANY=1 => only g1
        assertThat(countGroupMatches(List.of(g1, g2, g3), QuestionDifficulty.RECOGNITION,
                MatrixGroupDifficultyMode.CONTAINS_ANY, null, MatrixGroupMatchMode.CONTAINS_ANY)).isEqualTo(1);

        // ALL_CHILDREN questionTypes = [SINGLE_CHOICE] => g1, g2 (excludes g3 because it has SHORT_ANSWER)
        assertThat(countGroupMatches(List.of(g1, g2, g3), null,
                MatrixGroupDifficultyMode.AVERAGE_ROUNDED, List.of(QuestionType.SINGLE_CHOICE), MatrixGroupMatchMode.ALL_CHILDREN)).isEqualTo(2);
    }

    @Test
    void select_deterministicSeedProducesIdenticalOrderAndDisplayNumbering() {
        SingleQuestionCandidate q1 = single(1L, parentTopic, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of());
        SingleQuestionCandidate q2 = single(2L, parentTopic, "Toán", "12", 3, QuestionType.SINGLE_CHOICE, Set.of());
        SingleQuestionCandidate q3 = single(3L, parentTopic, "Toán", "12", 2, QuestionType.SINGLE_CHOICE, Set.of());
        GroupCandidate g1 = group(10L, parentTopic, "Toán", "12",
                List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                Set.of(QuestionType.SINGLE_CHOICE), List.of(2, 2, 2, 2), true, true, Set.of());

        MatrixSectionDefinition sec1 = section(true, true, false, List.of(
                singleCell(3, parentTopic, null, null),
                groupCell(1, parentTopic, null, 4, 4, null, null)
        ));
        MatrixSectionDefinition sec2 = section(false, false, true, List.of(
                singleCell(1, parentTopic, null, null)
        ));
        // Just verify sec1 numbering: q1(1), then group(2) + q3(2) shuffled inside level 2, then q2(3)
        // Put q4 in sec2 so no shortage
        SingleQuestionCandidate q4 = single(4L, parentTopic, "Toán", "12", 4, QuestionType.SINGLE_CHOICE, Set.of());

        Map<UUID, TopicBriefResponse> topics = Map.of(parentTopic, topicBrief(parentTopic, "Toán"));
        Map<UUID, Set<UUID>> descendants = Map.of(parentTopic, Set.of(parentTopic));

        MatrixSelectionInput input = new MatrixSelectionInput(
                "Toán", "12", List.of(sec1, sec2),
                List.of(q1, q2, q3, q4), List.of(g1),
                descendants, topics, Set.of(), Set.of(), 123456L,
                MatrixShortagePolicy.STRICT, true
        );

        MatrixSelectionResult run1 = selector.select(input);
        MatrixSelectionResult run2 = selector.select(input);

        List<String> labels1 = run1.sections().get(0).items().stream()
                .map(it -> it.displayNumber() != null ? it.displayNumber() : it.displayLabel())
                .toList();
        List<String> labels2 = run2.sections().get(0).items().stream()
                .map(it -> it.displayNumber() != null ? it.displayNumber() : it.displayLabel())
                .toList();
        assertThat(labels1).isEqualTo(labels2);
        List<Integer> sec1Levels = run1.sections().get(0).items().stream()
                .map(SelectedItem::sortDifficultyLevel)
                .toList();
        assertThat(sec1Levels).isSorted();
        assertThat(run1.sections().get(1).items().get(0).displayNumber()).isEqualTo("1"); // resetDisplayNumber=true
        assertThat(run1.totalQuestions()).isEqualTo(8); // 3 singles + 4 group children + 1 single

        // Không reset displayNumber: sau nhóm 4 câu con, câu tiếp theo là N + 4
        MatrixSectionDefinition sequential = section(false, false, false, List.of(
                singleCell(1, parentTopic, QuestionDifficulty.RECOGNITION, null),
                groupCell(1, parentTopic, null, 4, 4, null, null),
                singleCell(1, parentTopic, QuestionDifficulty.APPLICATION, null)
        ));
        MatrixSelectionResult seqRes = selector.select(new MatrixSelectionInput(
                "Toán", "12", List.of(sequential),
                List.of(q1, q2), List.of(g1),
                descendants, topics, Set.of(), Set.of(), 1L,
                MatrixShortagePolicy.STRICT, true
        ));
        List<SelectedItem> seqItems = seqRes.sections().get(0).items();
        assertThat(seqItems.get(0).displayNumber()).isEqualTo("1");
        assertThat(seqItems.get(1).displayLabel()).isEqualTo("Câu 2 - 5");
        assertThat(seqItems.get(2).displayNumber()).isEqualTo("6");
    }

    @Test
    void select_strictThrows409AndTopicMissingYieldsZeroCandidates() {
        UUID deletedTopic = UUID.randomUUID();
        MatrixCellDefinition cell = singleCell(1, deletedTopic, null, null);

        assertThatThrownBy(() -> selector.select(new MatrixSelectionInput(
                "Toán", "12",
                List.of(section(false, false, false, List.of(cell))),
                List.of(single(1L, parentTopic, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of())),
                List.of(),
                Map.of(), Map.of(), Set.of(), Set.of(), 1L,
                MatrixShortagePolicy.STRICT, true
        ))).isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXAM_MATRIX_INSUFFICIENT_QUESTIONS);

        MatrixSelectionResult bestEffort = selector.select(new MatrixSelectionInput(
                "Toán", "12",
                List.of(section(false, false, false, List.of(cell))),
                List.of(single(1L, parentTopic, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of())),
                List.of(),
                Map.of(), Map.of(), Set.of(), Set.of(), 1L,
                MatrixShortagePolicy.BEST_EFFORT, true
        ));
        assertThat(bestEffort.cellReports().get(0).topicMissing()).isTrue();
        assertThat(bestEffort.cellReports().get(0).availableCount()).isZero();
        assertThat(bestEffort.warnings()).isNotEmpty();
    }

    @Test
    void select_inheritsMatrixSubjectWhenTopicNullAndMatchesTagsAndAnswerSolution() {
        SingleQuestionCandidate math = single(1L, null, "Toán", "12", 1, QuestionType.SINGLE_CHOICE, Set.of("algebra", "hard"));
        SingleQuestionCandidate physics = single(2L, null, "Vật lý", "12", 1, QuestionType.SINGLE_CHOICE, Set.of("algebra", "hard"));
        SingleQuestionCandidate noSolution = new SingleQuestionCandidate(
                UUID.randomUUID(), 3L, QuestionType.SINGLE_CHOICE, 1, null, "Toán", "12",
                ownerId, ContentVisibility.PUBLIC, BigDecimal.ONE, true, false, Set.of("algebra", "hard")
        );

        MatrixCellDefinition cell = new MatrixCellDefinition(
                MatrixItemKind.SINGLE_QUESTION, 2, null, true, true, QuestionDifficulty.RECOGNITION,
                List.of(QuestionType.SINGLE_CHOICE), List.of("Algebra", "HARD"),
                true, true, null, null, null, null, null, "Filtered"
        );

        MatrixSelectionResult res = selector.select(new MatrixSelectionInput(
                "Toán", "12",
                List.of(section(false, false, false, List.of(cell))),
                List.of(math, physics, noSolution), List.of(),
                Map.of(), Map.of(), Set.of(), Set.of(), 1L,
                MatrixShortagePolicy.BEST_EFFORT, false
        ));
        assertThat(res.cellReports().get(0).availableCount()).isEqualTo(1);
        assertThat(res.sections().get(0).items().get(0).singleQuestion().id()).isEqualTo(math.id());

        MatrixBankSummaryResponse summary = selector.buildBankSummary(
                List.of(math, physics, noSolution), List.of(), "Toán", "12", null
        );
        assertThat(summary.totalSingleQuestions()).isEqualTo(2);
        assertThat(summary.singleByDifficulty()).containsEntry(1, 2L);
    }

    private int countGroupMatches(
            List<GroupCandidate> groups,
            QuestionDifficulty diff,
            MatrixGroupDifficultyMode diffMode,
            List<QuestionType> types,
            MatrixGroupMatchMode typeMode
    ) {
        MatrixCellDefinition cell = new MatrixCellDefinition(
                MatrixItemKind.QUESTION_GROUP, 10, parentTopic, true, true, diff,
                types, null, false, false, null, null, typeMode, diffMode, null, null
        );
        MatrixSelectionResult res = selector.select(new MatrixSelectionInput(
                "Anh", "12",
                List.of(section(false, false, false, List.of(cell))),
                List.of(), groups,
                Map.of(parentTopic, Set.of(parentTopic)),
                Map.of(parentTopic, topicBrief(parentTopic, "Reading")),
                Set.of(), Set.of(), 1L,
                MatrixShortagePolicy.BEST_EFFORT, false
        ));
        return res.cellReports().get(0).availableCount();
    }

    private MatrixSectionDefinition section(
            boolean shuffle,
            boolean sortByDiff,
            boolean resetDisplay,
            List<MatrixCellDefinition> cells
    ) {
        return new MatrixSectionDefinition("Phần I", "Title", null, null, shuffle, sortByDiff, resetDisplay, cells);
    }

    private MatrixCellDefinition singleCell(
            int count,
            UUID topicId,
            QuestionDifficulty diff,
            List<QuestionType> types
    ) {
        return new MatrixCellDefinition(
                MatrixItemKind.SINGLE_QUESTION, count, topicId, true, true, diff,
                types, null, false, false, null, null, null, null, null, null
        );
    }

    private MatrixCellDefinition groupCell(
            int count,
            UUID topicId,
            QuestionDifficulty diff,
            Integer minSize,
            Integer maxSize,
            MatrixGroupMatchMode typeMode,
            MatrixGroupDifficultyMode diffMode
    ) {
        return new MatrixCellDefinition(
                MatrixItemKind.QUESTION_GROUP, count, topicId, true, true, diff,
                null, null, false, false, minSize, maxSize, typeMode, diffMode, null, null
        );
    }

    private SingleQuestionCandidate single(
            long numericId,
            UUID topicId,
            String subject,
            String grade,
            Integer diffLevel,
            QuestionType type,
            Set<String> tags
    ) {
        return new SingleQuestionCandidate(
                UUID.randomUUID(), numericId, type, diffLevel, topicId, subject, grade,
                ownerId, ContentVisibility.PUBLIC, BigDecimal.ONE, true, true, tags
        );
    }

    private GroupCandidate group(
            long numericId,
            UUID topicId,
            String subject,
            String grade,
            List<UUID> childIds,
            Set<QuestionType> types,
            List<Integer> diffs,
            boolean allAns,
            boolean allSol,
            Set<String> tags
    ) {
        Map<Integer, Integer> dist = new TreeMap<>();
        int sum = 0;
        int cnt = 0;
        for (Integer d : diffs) {
            if (d != null) {
                dist.merge(d, 1, Integer::sum);
                sum += d;
                cnt++;
            }
        }
        Double avg = cnt > 0 ? ((double) sum) / cnt : null;
        Integer computed = avg != null ? (int) Math.round(avg) : null;
        return new GroupCandidate(
                UUID.randomUUID(), numericId, topicId, subject, grade,
                ownerId, ContentVisibility.PUBLIC, null, tags,
                childIds, childIds.size(), types, diffs, dist, avg, computed, allAns, allSol
        );
    }

    private TopicBriefResponse topicBrief(UUID id, String fullPath) {
        return new TopicBriefResponse(id, null, null, null, null, fullPath, fullPath);
    }
}
