package com.edu.exam.examsession.service;

import com.edu.exam.exam.entity.Exam;
import com.edu.exam.exam.entity.ExamSection;
import com.edu.exam.exam.entity.ExamSectionItem;
import com.edu.exam.exam.entity.ExamSectionItemType;
import com.edu.exam.exam.repository.ExamSectionItemRepository;
import com.edu.exam.exam.repository.ExamSectionRepository;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestionGroup;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import org.springframework.stereotype.Component;

/**
 * Đóng gói bất biến toàn bộ cây đề thi ({@code Exam -> Sections -> Items -> Groups/Questions})
 * bằng truy vấn batch (không N+1) tại thời điểm {@code PUBLISH} kỳ thi hoặc bắt đầu luyện tập.
 */
@Component
@RequiredArgsConstructor
public class ExamSnapshotBuilder {

    private static final BigDecimal DEFAULT_QUESTION_POINTS = BigDecimal.ONE;

    private final ExamSectionRepository examSectionRepository;
    private final ExamSectionItemRepository examSectionItemRepository;
    private final QuestionRepository questionRepository;
    private final QuestionGroupRepository questionGroupRepository;
    private final QuestionGroupItemRepository questionGroupItemRepository;

    public ExamSnapshot buildSnapshot(Exam exam) {
        List<ExamSection> sections = examSectionRepository.findByExamIdOrderByOrderIndexAsc(exam.getId());
        if (sections.isEmpty()) {
            throw new AppException(ErrorCode.EXAM_INVALID_STATE, "Cannot snapshot an exam with no sections");
        }

        List<UUID> sectionIds = sections.stream().map(ExamSection::getId).toList();
        Map<UUID, List<ExamSectionItem>> itemsBySection = examSectionItemRepository
                .findBySectionIdInOrderBySectionIdAscOrderIndexAsc(sectionIds)
                .stream()
                .collect(Collectors.groupingBy(ExamSectionItem::getSectionId));

        Set<UUID> questionIds = new LinkedHashSet<>();
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (List<ExamSectionItem> list : itemsBySection.values()) {
            for (ExamSectionItem item : list) {
                if (item.getItemType() == ExamSectionItemType.QUESTION && item.getQuestionId() != null) {
                    questionIds.add(item.getQuestionId());
                } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP && item.getQuestionGroupId() != null) {
                    groupIds.add(item.getQuestionGroupId());
                }
            }
        }

        Map<UUID, QuestionGroup> groupsById = groupIds.isEmpty()
                ? Map.of()
                : questionGroupRepository.findAllByIdInAndStatusNot(groupIds, QuestionGroupStatus.DELETED).stream()
                        .collect(Collectors.toMap(QuestionGroup::getId, Function.identity()));

        Map<UUID, List<QuestionGroupItem>> groupItemsByGroupId = groupIds.isEmpty()
                ? Map.of()
                : questionGroupItemRepository.findByGroupIdInOrderByGroupIdAscOrderIndexAsc(groupIds).stream()
                        .collect(Collectors.groupingBy(QuestionGroupItem::getGroupId));

        for (List<QuestionGroupItem> gItems : groupItemsByGroupId.values()) {
            for (QuestionGroupItem gi : gItems) {
                questionIds.add(gi.getQuestionId());
            }
        }

        Map<UUID, Question> questionsById = questionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(questionIds, QuestionStatus.DELETED).stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity()));

        int questionOrderCounter = 0;
        BigDecimal computedTotalPoints = BigDecimal.ZERO;
        List<SnapshotSection> snapshotSections = new ArrayList<>(sections.size());

        for (ExamSection section : sections) {
            List<ExamSectionItem> secItems = itemsBySection.getOrDefault(section.getId(), List.of());
            int sectionQuestionCount = countQuestionsInSection(secItems, groupItemsByGroupId, questionsById);
            BigDecimal fallbackSectionShare = (section.getPoints() != null && section.getPoints().signum() > 0 && sectionQuestionCount > 0)
                    ? section.getPoints().divide(BigDecimal.valueOf(sectionQuestionCount), 2, RoundingMode.HALF_UP)
                    : DEFAULT_QUESTION_POINTS;

            List<SnapshotItem> snapshotItems = new ArrayList<>(secItems.size());
            for (ExamSectionItem item : secItems) {
                if (item.getItemType() == ExamSectionItemType.QUESTION) {
                    Question q = item.getQuestionId() != null ? questionsById.get(item.getQuestionId()) : null;
                    if (q == null) {
                        continue;
                    }
                    BigDecimal maxPts = resolvePoints(item.getPointsOverride(), null, q.getDefaultPoints(), fallbackSectionShare);
                    SnapshotQuestion sq = toSnapshotQuestion(q, ++questionOrderCounter, maxPts);
                    computedTotalPoints = computedTotalPoints.add(maxPts);
                    snapshotItems.add(new SnapshotItem(
                            item.getId(), item.getOrderIndex(), item.getItemType().name(),
                            item.getDisplayNumber(), item.getDisplayLabel(), sq, null
                    ));
                } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP) {
                    QuestionGroup group = item.getQuestionGroupId() != null ? groupsById.get(item.getQuestionGroupId()) : null;
                    if (group == null) {
                        continue;
                    }
                    List<QuestionGroupItem> gItems = groupItemsByGroupId.getOrDefault(group.getId(), List.of());
                    List<SnapshotQuestion> children = new ArrayList<>(gItems.size());
                    BigDecimal groupOverrideShare = (item.getPointsOverride() != null && !gItems.isEmpty())
                            ? item.getPointsOverride().divide(BigDecimal.valueOf(gItems.size()), 2, RoundingMode.HALF_UP)
                            : null;
                    for (QuestionGroupItem gi : gItems) {
                        Question childQ = questionsById.get(gi.getQuestionId());
                        if (childQ == null) {
                            continue;
                        }
                        BigDecimal maxPts = resolvePoints(
                                gi.getPointsOverride(), groupOverrideShare, childQ.getDefaultPoints(), fallbackSectionShare
                        );
                        children.add(toSnapshotQuestion(childQ, ++questionOrderCounter, maxPts));
                        computedTotalPoints = computedTotalPoints.add(maxPts);
                    }
                    if (children.isEmpty()) {
                        continue;
                    }
                    SnapshotQuestionGroup sg = new SnapshotQuestionGroup(
                            group.getId(), group.getNumericId(), group.getLabel(),
                            group.getTitle(), group.getIntroduction(), children
                    );
                    snapshotItems.add(new SnapshotItem(
                            item.getId(), item.getOrderIndex(), item.getItemType().name(),
                            item.getDisplayNumber(), item.getDisplayLabel(), null, sg
                    ));
                }
            }
            snapshotSections.add(new SnapshotSection(
                    section.getId(), section.getOrderIndex(), section.getLabel(),
                    section.getTitle(), section.getIntroduction(), section.getPoints(), snapshotItems
            ));
        }

        if (questionOrderCounter == 0) {
            throw new AppException(ErrorCode.EXAM_INVALID_STATE, "Cannot snapshot an exam with zero questions");
        }

        BigDecimal totalPoints = computedTotalPoints.setScale(2, RoundingMode.HALF_UP);
        return new ExamSnapshot(
                exam.getId(),
                exam.getNumericId(),
                exam.getTitle(),
                exam.getSubject(),
                exam.getGrade(),
                exam.getDurationMinutes(),
                totalPoints,
                questionOrderCounter,
                exam.getInstructions(),
                exam.getClosing(),
                snapshotSections,
                Instant.now()
        );
    }

    private int countQuestionsInSection(
            List<ExamSectionItem> items,
            Map<UUID, List<QuestionGroupItem>> groupItemsByGroupId,
            Map<UUID, Question> questionsById
    ) {
        int count = 0;
        for (ExamSectionItem item : items) {
            if (item.getItemType() == ExamSectionItemType.QUESTION && item.getQuestionId() != null) {
                if (questionsById.containsKey(item.getQuestionId())) {
                    count++;
                }
            } else if (item.getItemType() == ExamSectionItemType.QUESTION_GROUP && item.getQuestionGroupId() != null) {
                for (QuestionGroupItem gi : groupItemsByGroupId.getOrDefault(item.getQuestionGroupId(), List.of())) {
                    if (questionsById.containsKey(gi.getQuestionId())) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private BigDecimal resolvePoints(
            BigDecimal primaryOverride,
            BigDecimal secondaryOverride,
            BigDecimal questionDefault,
            BigDecimal fallback
    ) {
        if (primaryOverride != null && primaryOverride.signum() > 0) {
            return primaryOverride.setScale(2, RoundingMode.HALF_UP);
        }
        if (secondaryOverride != null && secondaryOverride.signum() > 0) {
            return secondaryOverride.setScale(2, RoundingMode.HALF_UP);
        }
        if (questionDefault != null && questionDefault.signum() > 0) {
            return questionDefault.setScale(2, RoundingMode.HALF_UP);
        }
        return fallback.setScale(2, RoundingMode.HALF_UP);
    }

    private SnapshotQuestion toSnapshotQuestion(Question q, int order, BigDecimal maxPoints) {
        return new SnapshotQuestion(
                q.getId(),
                q.getNumericId(),
                order,
                q.getType(),
                q.getContent(),
                q.getPayload(),
                q.getAnswer(),
                q.getSolution(),
                q.getTopicId(),
                q.getDifficultyLevel(),
                maxPoints
        );
    }
}
