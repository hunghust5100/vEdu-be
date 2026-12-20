package com.edu.exam.attempt.service;

import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestionGroup;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Tạo {@code paper_snapshot} riêng cho từng lượt làm bài: hỗ trợ lọc section, lọc câu sai để làm lại
 * và trộn thứ tự câu hỏi / phương án xác định theo {@code shuffleSeed}.
 */
@Component
public class AttemptPaperBuilder {

    public ExamSnapshot buildPaper(
            ExamSnapshot source,
            long shuffleSeed,
            boolean shuffleQuestions,
            boolean shuffleOptions,
            Set<UUID> sectionFilter,
            Set<UUID> questionIdFilter
    ) {
        Random random = new Random(shuffleSeed);
        List<SnapshotSection> sections = new ArrayList<>();
        int questionOrder = 0;
        BigDecimal totalPoints = BigDecimal.ZERO;

        for (SnapshotSection sec : source.sections()) {
            if (sectionFilter != null && !sectionFilter.isEmpty() && !sectionFilter.contains(sec.sectionId())) {
                continue;
            }
            List<SnapshotItem> filteredItems = new ArrayList<>();
            for (SnapshotItem item : sec.items()) {
                if (item.question() != null) {
                    if (questionIdFilter == null || questionIdFilter.contains(item.question().questionId())) {
                        filteredItems.add(item);
                    }
                } else if (item.questionGroup() != null) {
                    List<SnapshotQuestion> children = item.questionGroup().children().stream()
                            .filter(c -> questionIdFilter == null || questionIdFilter.contains(c.questionId()))
                            .toList();
                    if (!children.isEmpty()) {
                        SnapshotQuestionGroup g = item.questionGroup();
                        filteredItems.add(new SnapshotItem(
                                item.itemId(), item.orderIndex(), item.itemType(),
                                item.displayNumber(), item.displayLabel(), null,
                                new SnapshotQuestionGroup(g.groupId(), g.numericId(), g.label(), g.title(), g.introduction(), children)
                        ));
                    }
                }
            }
            if (filteredItems.isEmpty()) {
                continue;
            }
            if (shuffleQuestions) {
                Collections.shuffle(filteredItems, random);
            }

            List<SnapshotItem> rebuiltItems = new ArrayList<>(filteredItems.size());
            for (int i = 0; i < filteredItems.size(); i++) {
                SnapshotItem item = filteredItems.get(i);
                if (item.question() != null) {
                    SnapshotQuestion q = item.question();
                    QuestionPayload maybeShuffled = maybeShufflePayloadOptions(q.payload(), shuffleOptions, random);
                    totalPoints = totalPoints.add(q.maxPoints());
                    rebuiltItems.add(new SnapshotItem(
                            item.itemId(), i, item.itemType(),
                            shuffleQuestions ? String.valueOf(questionOrder + 1) : item.displayNumber(),
                            item.displayLabel(),
                            new SnapshotQuestion(
                                    q.questionId(), q.numericId(), ++questionOrder, q.type(),
                                    q.content(), maybeShuffled, q.answerKey(), q.solution(),
                                    q.topicId(), q.difficultyLevel(), q.maxPoints()
                            ),
                            null
                    ));
                } else if (item.questionGroup() != null) {
                    SnapshotQuestionGroup g = item.questionGroup();
                    List<SnapshotQuestion> rebuiltChildren = new ArrayList<>(g.children().size());
                    for (SnapshotQuestion child : g.children()) {
                        QuestionPayload maybeShuffled = maybeShufflePayloadOptions(child.payload(), shuffleOptions, random);
                        totalPoints = totalPoints.add(child.maxPoints());
                        rebuiltChildren.add(new SnapshotQuestion(
                                child.questionId(), child.numericId(), ++questionOrder, child.type(),
                                child.content(), maybeShuffled, child.answerKey(), child.solution(),
                                child.topicId(), child.difficultyLevel(), child.maxPoints()
                        ));
                    }
                    rebuiltItems.add(new SnapshotItem(
                            item.itemId(), i, item.itemType(),
                            item.displayNumber(), item.displayLabel(), null,
                            new SnapshotQuestionGroup(g.groupId(), g.numericId(), g.label(), g.title(), g.introduction(), rebuiltChildren)
                    ));
                }
            }
            sections.add(new SnapshotSection(
                    sec.sectionId(), sections.size(), sec.label(), sec.title(),
                    sec.introduction(), sec.points(), rebuiltItems
            ));
        }

        return new ExamSnapshot(
                source.examId(),
                source.examNumericId(),
                source.title(),
                source.subject(),
                source.grade(),
                source.durationMinutes(),
                totalPoints.setScale(2, RoundingMode.HALF_UP),
                questionOrder,
                source.instructions(),
                source.closing(),
                sections,
                Instant.now()
        );
    }

    public List<SnapshotQuestion> flattenQuestions(ExamSnapshot snapshot) {
        List<SnapshotQuestion> result = new ArrayList<>();
        if (snapshot == null || snapshot.sections() == null) {
            return result;
        }
        for (SnapshotSection sec : snapshot.sections()) {
            for (SnapshotItem item : sec.items()) {
                if (item.question() != null) {
                    result.add(item.question());
                } else if (item.questionGroup() != null && item.questionGroup().children() != null) {
                    result.addAll(item.questionGroup().children());
                }
            }
        }
        return result;
    }

    private QuestionPayload maybeShufflePayloadOptions(QuestionPayload payload, boolean sessionShuffle, Random random) {
        if (!sessionShuffle || payload == null) {
            return payload;
        }
        return switch (payload) {
            case QuestionPayload.SingleChoicePayload sc -> {
                if (Boolean.FALSE.equals(sc.shuffleOptions()) || sc.options() == null) {
                    yield sc;
                }
                List<QuestionOption> copy = new ArrayList<>(sc.options());
                Collections.shuffle(copy, random);
                yield new QuestionPayload.SingleChoicePayload(copy, sc.shuffleOptions());
            }
            case QuestionPayload.MultipleChoicePayload mc -> {
                if (Boolean.FALSE.equals(mc.shuffleOptions()) || mc.options() == null) {
                    yield mc;
                }
                List<QuestionOption> copy = new ArrayList<>(mc.options());
                Collections.shuffle(copy, random);
                yield new QuestionPayload.MultipleChoicePayload(copy, mc.shuffleOptions(), mc.partialCredit());
            }
            default -> payload;
        };
    }
}
