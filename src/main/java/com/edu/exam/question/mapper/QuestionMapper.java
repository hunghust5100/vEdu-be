package com.edu.exam.question.mapper;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chuyển đổi thực thể {@link Question} sang DTO phản hồi (kèm gom và gắn Presigned URL đa phương tiện hàng loạt).
 */
@Component
@RequiredArgsConstructor
public class QuestionMapper {

    private static final int SUMMARY_PREVIEW_MAX_LENGTH = 240;

    private final ContentBlockService contentBlockService;

    public void collectMediaFileIds(Question question, Set<UUID> sink) {
        if (question == null) {
            return;
        }
        contentBlockService.collectFileIds(question.getContent(), sink);
        contentBlockService.collectFileIds(question.getSolution(), sink);
        collectPayloadMediaFileIds(question.getPayload(), sink);
        collectAnswerMediaFileIds(question.getAnswer(), sink);
    }

    public QuestionResponse toResponse(Question question, Map<UUID, String> resolvedUrls) {
        return toResponse(question, resolvedUrls, Map.of());
    }

    public QuestionResponse toResponse(
            Question question,
            Map<UUID, String> resolvedUrls,
            Map<UUID, TopicBriefResponse> topicsById
    ) {
        List<ContentBlock> content = contentBlockService.enrichMediaUrls(question.getContent(), resolvedUrls);
        List<ContentBlock> solution = contentBlockService.enrichMediaUrls(question.getSolution(), resolvedUrls);
        QuestionPayload payload = enrichPayload(question.getPayload(), resolvedUrls);
        QuestionAnswer answer = enrichAnswer(question.getAnswer(), resolvedUrls);

        Integer diffLevel = resolveDifficultyLevel(question);
        String diffLabel = question.getDifficulty() != null ? question.getDifficulty().getLabel() : null;
        TopicBriefResponse topicBrief = (question.getTopicId() != null && topicsById != null)
                ? topicsById.get(question.getTopicId())
                : null;

        return new QuestionResponse(
                question.getId(),
                question.getNumericId(),
                question.getType(),
                content,
                payload,
                answer,
                solution,
                question.getDefaultPoints(),
                question.getSubject(),
                question.getGrade(),
                question.getDifficulty(),
                diffLevel,
                diffLabel,
                topicBrief,
                question.getTags() != null ? question.getTags() : List.of(),
                question.getStatus(),
                question.getVisibility(),
                question.getOwnerId(),
                question.getSourceMeta(),
                question.getOcrFlags(),
                question.getVersion(),
                question.getCreatedAt(),
                question.getUpdatedAt()
        );
    }

    public QuestionSummaryResponse toSummaryResponse(Question question) {
        return toSummaryResponse(question, Map.of());
    }

    public QuestionSummaryResponse toSummaryResponse(
            Question question,
            Map<UUID, TopicBriefResponse> topicsById
    ) {
        String preview = question.getPlainText();
        if (preview != null && preview.length() > SUMMARY_PREVIEW_MAX_LENGTH) {
            preview = preview.substring(0, SUMMARY_PREVIEW_MAX_LENGTH) + "...";
        }
        Integer diffLevel = resolveDifficultyLevel(question);
        String diffLabel = question.getDifficulty() != null ? question.getDifficulty().getLabel() : null;
        TopicBriefResponse topicBrief = (question.getTopicId() != null && topicsById != null)
                ? topicsById.get(question.getTopicId())
                : null;

        return new QuestionSummaryResponse(
                question.getId(),
                question.getNumericId(),
                question.getType(),
                preview != null ? preview : "",
                question.getDefaultPoints(),
                question.getSubject(),
                question.getGrade(),
                question.getDifficulty(),
                diffLevel,
                diffLabel,
                topicBrief,
                question.getTags() != null ? question.getTags() : List.of(),
                question.getAnswer() != null,
                question.getSolution() != null && !question.getSolution().isEmpty(),
                question.getStatus(),
                question.getVisibility(),
                question.getOwnerId(),
                question.getCreatedAt(),
                question.getUpdatedAt()
        );
    }

    private Integer resolveDifficultyLevel(Question question) {
        if (question.getDifficultyLevel() != null) {
            return question.getDifficultyLevel();
        }
        return question.getDifficulty() != null ? question.getDifficulty().getLevel() : null;
    }

    private void collectPayloadMediaFileIds(QuestionPayload payload, Set<UUID> sink) {
        if (payload == null) {
            return;
        }
        switch (payload) {
            case QuestionPayload.SingleChoicePayload sc -> collectOptionsMedia(sc.options(), sink);
            case QuestionPayload.MultipleChoicePayload mc -> collectOptionsMedia(mc.options(), sink);
            case QuestionPayload.TrueFalseMultiPayload tfm -> collectOptionsMedia(tfm.statements(), sink);
            case QuestionPayload.DragAndDropPayload dnd -> collectOptionsMedia(dnd.choices(), sink);
            case QuestionPayload.EssayPayload essay -> {
                if (essay.parts() != null) {
                    for (EssayPart part : essay.parts()) {
                        contentBlockService.collectFileIds(part.content(), sink);
                        contentBlockService.collectFileIds(part.answer(), sink);
                        contentBlockService.collectFileIds(part.solution(), sink);
                    }
                }
                if (essay.rubric() != null) {
                    for (EssayRubricItem item : essay.rubric()) {
                        contentBlockService.collectFileIds(item.criterion(), sink);
                    }
                }
            }
            case QuestionPayload.ShortAnswerPayload ignored -> {
            }
            case QuestionPayload.TrueFalsePayload ignored -> {
            }
        }
    }

    private void collectAnswerMediaFileIds(QuestionAnswer answer, Set<UUID> sink) {
        if (answer instanceof QuestionAnswer.EssayAnswer essayAnswer) {
            contentBlockService.collectFileIds(essayAnswer.content(), sink);
        }
    }

    private void collectOptionsMedia(List<QuestionOption> options, Set<UUID> sink) {
        if (options == null) {
            return;
        }
        for (QuestionOption option : options) {
            if (option != null) {
                contentBlockService.collectFileIds(option.content(), sink);
            }
        }
    }

    private QuestionPayload enrichPayload(QuestionPayload payload, Map<UUID, String> resolvedUrls) {
        if (payload == null || resolvedUrls == null || resolvedUrls.isEmpty()) {
            return payload;
        }
        return switch (payload) {
            case QuestionPayload.SingleChoicePayload sc ->
                    new QuestionPayload.SingleChoicePayload(enrichOptions(sc.options(), resolvedUrls), sc.shuffleOptions());
            case QuestionPayload.MultipleChoicePayload mc ->
                    new QuestionPayload.MultipleChoicePayload(
                            enrichOptions(mc.options(), resolvedUrls),
                            mc.shuffleOptions(),
                            mc.partialCredit()
                    );
            case QuestionPayload.TrueFalseMultiPayload tfm ->
                    new QuestionPayload.TrueFalseMultiPayload(enrichOptions(tfm.statements(), resolvedUrls));
            case QuestionPayload.DragAndDropPayload dnd ->
                    new QuestionPayload.DragAndDropPayload(
                            dnd.blanks(),
                            enrichOptions(dnd.choices(), resolvedUrls),
                            dnd.allowReuseChoice()
                    );
            case QuestionPayload.EssayPayload essay -> new QuestionPayload.EssayPayload(
                    essay.parts() == null ? null : essay.parts().stream()
                            .map(part -> new EssayPart(
                                    part.label(),
                                    contentBlockService.enrichMediaUrls(part.content(), resolvedUrls),
                                    part.points(),
                                    contentBlockService.enrichMediaUrls(part.answer(), resolvedUrls),
                                    contentBlockService.enrichMediaUrls(part.solution(), resolvedUrls),
                                    part.source()
                            ))
                            .toList(),
                    essay.rubric() == null ? null : essay.rubric().stream()
                            .map(item -> new EssayRubricItem(
                                    contentBlockService.enrichMediaUrls(item.criterion(), resolvedUrls),
                                    item.points()
                            ))
                            .toList(),
                    essay.maxWords()
            );
            case QuestionPayload.ShortAnswerPayload sa -> sa;
            case QuestionPayload.TrueFalsePayload tf -> tf;
        };
    }

    private QuestionAnswer enrichAnswer(QuestionAnswer answer, Map<UUID, String> resolvedUrls) {
        if (answer instanceof QuestionAnswer.EssayAnswer essayAnswer
                && resolvedUrls != null
                && !resolvedUrls.isEmpty()) {
            return new QuestionAnswer.EssayAnswer(
                    contentBlockService.enrichMediaUrls(essayAnswer.content(), resolvedUrls)
            );
        }
        return answer;
    }

    private List<QuestionOption> enrichOptions(List<QuestionOption> options, Map<UUID, String> resolvedUrls) {
        if (options == null) {
            return null;
        }
        return options.stream()
                .map(opt -> new QuestionOption(
                        opt.key(),
                        contentBlockService.enrichMediaUrls(opt.content(), resolvedUrls)
                ))
                .toList();
    }
}
