package com.edu.exam.attempt.service;

import com.edu.exam.attempt.dto.AttemptPaperResponse;
import com.edu.exam.attempt.dto.AttemptPaperResponse.PaperItem;
import com.edu.exam.attempt.dto.AttemptPaperResponse.PaperQuestion;
import com.edu.exam.attempt.dto.AttemptPaperResponse.PaperQuestionGroup;
import com.edu.exam.attempt.dto.AttemptPaperResponse.PaperSection;
import com.edu.exam.attempt.dto.AttemptPaperResponse.SavedAnswerState;
import com.edu.exam.attempt.entity.AttemptAnswer;
import com.edu.exam.attempt.entity.ExamAttempt;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.examsession.model.ExamSnapshot;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotItem;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestion;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotQuestionGroup;
import com.edu.exam.examsession.model.ExamSnapshot.SnapshotSection;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chuyển đổi {@link ExamSnapshot} nội bộ sang {@link AttemptPaperResponse} an toàn cho học sinh đang làm bài:
 * <ul>
 *   <li>Loại bỏ tuyệt đối {@code answerKey} và {@code solution}.</li>
 *   <li>Loại bỏ {@code EssayPayload.rubric} và {@code EssayPart.answer} / {@code EssayPart.solution}.</li>
 *   <li>Gom toàn bộ {@code fileId} và resolve Presigned URL động theo batch.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AttemptPaperSanitizer {

    private final ContentBlockService contentBlockService;

    public AttemptPaperResponse toSanitizedPaper(ExamAttempt attempt, List<AttemptAnswer> savedAnswers) {
        ExamSnapshot snap = attempt.getPaperSnapshot();
        Set<UUID> fileIds = new LinkedHashSet<>();
        collectSnapshotFileIds(snap, fileIds);
        Map<UUID, String> resolvedUrls = fileIds.isEmpty() ? Map.of() : contentBlockService.resolveUrls(fileIds);

        List<ContentBlock> instructions = enrich(snap.instructions(), resolvedUrls);
        List<ContentBlock> closing = enrich(snap.closing(), resolvedUrls);

        List<PaperSection> paperSections = new ArrayList<>(snap.sections().size());
        for (SnapshotSection sec : snap.sections()) {
            List<PaperItem> paperItems = new ArrayList<>(sec.items().size());
            for (SnapshotItem item : sec.items()) {
                if (item.question() != null) {
                    paperItems.add(new PaperItem(
                            item.itemId(), item.orderIndex(), item.itemType(),
                            item.displayNumber(), item.displayLabel(),
                            sanitizeQuestion(item.question(), resolvedUrls), null
                    ));
                } else if (item.questionGroup() != null) {
                    SnapshotQuestionGroup g = item.questionGroup();
                    List<PaperQuestion> children = g.children().stream()
                            .map(c -> sanitizeQuestion(c, resolvedUrls))
                            .toList();
                    paperItems.add(new PaperItem(
                            item.itemId(), item.orderIndex(), item.itemType(),
                            item.displayNumber(), item.displayLabel(), null,
                            new PaperQuestionGroup(
                                    g.groupId(), g.numericId(), g.label(), g.title(),
                                    enrich(g.introduction(), resolvedUrls), children
                            )
                    ));
                }
            }
            paperSections.add(new PaperSection(
                    sec.sectionId(), sec.orderIndex(), sec.label(), sec.title(),
                    enrich(sec.introduction(), resolvedUrls), sec.points(), paperItems
            ));
        }

        List<SavedAnswerState> savedStates = savedAnswers.stream()
                .map(a -> new SavedAnswerState(
                        a.getQuestionId(), a.getResponsePayload(), a.getAttachmentFileIds(),
                        a.isFlagged(), a.getAnsweredAt()
                ))
                .toList();

        return new AttemptPaperResponse(
                attempt.getId(),
                attempt.getNumericId(),
                attempt.getMode(),
                attempt.getExamId(),
                attempt.getExamSessionId(),
                snap.title(),
                snap.subject(),
                snap.grade(),
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                attempt.getStartedAt(),
                attempt.getExpiresAt(),
                attempt.getMaxScore(),
                snap.totalQuestions(),
                instructions,
                closing,
                attempt.getPracticeConfig(),
                paperSections,
                savedStates
        );
    }

    private PaperQuestion sanitizeQuestion(SnapshotQuestion q, Map<UUID, String> resolvedUrls) {
        return new PaperQuestion(
                q.questionId(),
                q.numericId(),
                q.questionOrder(),
                q.type(),
                enrich(q.content(), resolvedUrls),
                sanitizePayload(q.payload(), resolvedUrls),
                q.maxPoints()
        );
    }

    private QuestionPayload sanitizePayload(QuestionPayload payload, Map<UUID, String> resolvedUrls) {
        if (payload == null) {
            return null;
        }
        return switch (payload) {
            case QuestionPayload.EssayPayload essay -> {
                List<EssayPart> sanitizedParts = essay.parts() == null ? null : essay.parts().stream()
                        .map(p -> new EssayPart(
                                p.label(),
                                enrich(p.content(), resolvedUrls),
                                p.points(),
                                null,
                                null,
                                p.source()
                        ))
                        .toList();
                // Strip rubric tuyệt đối khỏi đề trả cho học sinh đang làm bài
                yield new QuestionPayload.EssayPayload(sanitizedParts, null, essay.maxWords());
            }
            case QuestionPayload.SingleChoicePayload sc ->
                    new QuestionPayload.SingleChoicePayload(enrichOptions(sc.options(), resolvedUrls), sc.shuffleOptions());
            case QuestionPayload.MultipleChoicePayload mc ->
                    new QuestionPayload.MultipleChoicePayload(enrichOptions(mc.options(), resolvedUrls), mc.shuffleOptions(), mc.partialCredit());
            case QuestionPayload.TrueFalseMultiPayload tfm ->
                    new QuestionPayload.TrueFalseMultiPayload(enrichOptions(tfm.statements(), resolvedUrls));
            case QuestionPayload.DragAndDropPayload dd ->
                    new QuestionPayload.DragAndDropPayload(dd.blanks(), enrichOptions(dd.choices(), resolvedUrls), dd.allowReuseChoice());
            case QuestionPayload.ShortAnswerPayload sa -> sa;
            case QuestionPayload.TrueFalsePayload tf -> tf;
        };
    }

    private List<QuestionOption> enrichOptions(List<QuestionOption> options, Map<UUID, String> resolvedUrls) {
        if (options == null) {
            return null;
        }
        return options.stream()
                .map(opt -> new QuestionOption(opt.key(), enrich(opt.content(), resolvedUrls)))
                .toList();
    }

    private List<ContentBlock> enrich(List<ContentBlock> blocks, Map<UUID, String> resolvedUrls) {
        if (blocks == null || blocks.isEmpty() || resolvedUrls.isEmpty()) {
            return blocks;
        }
        return contentBlockService.enrichMediaUrls(blocks, resolvedUrls);
    }

    private void collectSnapshotFileIds(ExamSnapshot snap, Set<UUID> sink) {
        if (snap == null) {
            return;
        }
        contentBlockService.collectFileIds(snap.instructions(), sink);
        contentBlockService.collectFileIds(snap.closing(), sink);
        if (snap.sections() == null) {
            return;
        }
        for (SnapshotSection sec : snap.sections()) {
            contentBlockService.collectFileIds(sec.introduction(), sink);
            for (SnapshotItem item : sec.items()) {
                if (item.question() != null) {
                    collectQuestionFileIds(item.question(), sink);
                } else if (item.questionGroup() != null) {
                    contentBlockService.collectFileIds(item.questionGroup().introduction(), sink);
                    item.questionGroup().children().forEach(c -> collectQuestionFileIds(c, sink));
                }
            }
        }
    }

    private void collectQuestionFileIds(SnapshotQuestion q, Set<UUID> sink) {
        contentBlockService.collectFileIds(q.content(), sink);
        if (q.payload() == null) {
            return;
        }
        switch (q.payload()) {
            case QuestionPayload.SingleChoicePayload sc -> collectOptionsFileIds(sc.options(), sink);
            case QuestionPayload.MultipleChoicePayload mc -> collectOptionsFileIds(mc.options(), sink);
            case QuestionPayload.TrueFalseMultiPayload tfm -> collectOptionsFileIds(tfm.statements(), sink);
            case QuestionPayload.DragAndDropPayload dd -> collectOptionsFileIds(dd.choices(), sink);
            case QuestionPayload.EssayPayload essay -> {
                if (essay.parts() != null) {
                    essay.parts().forEach(p -> contentBlockService.collectFileIds(p.content(), sink));
                }
            }
            default -> {
            }
        }
    }

    private void collectOptionsFileIds(List<QuestionOption> options, Set<UUID> sink) {
        if (options == null) {
            return;
        }
        for (QuestionOption opt : options) {
            if (opt != null) {
                contentBlockService.collectFileIds(opt.content(), sink);
            }
        }
    }
}
