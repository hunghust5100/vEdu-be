package com.edu.exam.question.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.question.dto.QuestionResponse;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import com.edu.exam.question.dto.UpdateQuestionRequest;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.question.repository.QuestionSpecification;
import com.edu.exam.question.service.QuestionDeletionHook;
import com.edu.exam.question.service.QuestionService;
import com.edu.exam.question.service.QuestionValidator;
import com.edu.exam.question.service.QuestionValidator.ValidatedQuestionData;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.UserRole;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ quản lý Ngân hàng Câu hỏi (đủ 7 loại, ID số tăng dần từ 1, phân quyền sở hữu và No-FK hooks).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionServiceImpl implements QuestionService {

    private final QuestionRepository questionRepository;
    private final QuestionMapper questionMapper;
    private final QuestionValidator questionValidator;
    private final ContentBlockService contentBlockService;
    private final NumericIdGenerator numericIdGenerator;
    private final TopicService topicService;
    private final List<QuestionDeletionHook> deletionHooks;

    @Override
    @Transactional
    public QuestionResponse createQuestion(CreateQuestionRequest request, UserPrincipal actor) {
        Question saved = createQuestionEntity(request, actor);
        return toResponseWithMedia(saved, true);
    }

    @Override
    @Transactional
    public Question createQuestionEntity(CreateQuestionRequest request, UserPrincipal actor) {
        ValidatedQuestionData validated = questionValidator.validateAndNormalize(
                request.type(),
                request.content(),
                request.payload(),
                request.answer(),
                request.solution(),
                request.tags(),
                actor
        );

        Topic resolvedTopic = request.topicId() != null ? topicService.requireActiveTopic(request.topicId()) : null;
        String resolvedSubject = trimToNull(request.subject());
        if (resolvedSubject == null && resolvedTopic != null) {
            resolvedSubject = resolvedTopic.getSubject();
        }
        Integer resolvedDifficultyLevel = request.difficulty() != null ? request.difficulty().getLevel() : null;

        QuestionStatus resolvedStatus = resolveEditableStatus(request.status(), QuestionStatus.ACTIVE);
        ContentVisibility resolvedVisibility = request.visibility() != null
                ? request.visibility()
                : ContentVisibility.PRIVATE;

        Question entity = Question.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.QUESTION))
                .type(request.type())
                .content(validated.content())
                .payload(validated.payload())
                .answer(validated.answer())
                .solution(validated.solution())
                .defaultPoints(request.defaultPoints())
                .subject(resolvedSubject)
                .grade(trimToNull(request.grade()))
                .difficulty(request.difficulty())
                .difficultyLevel(resolvedDifficultyLevel)
                .topicId(resolvedTopic != null ? resolvedTopic.getId() : null)
                .tags(validated.tags())
                .plainText(validated.plainText())
                .status(resolvedStatus)
                .visibility(resolvedVisibility)
                .ownerId(actor.getId())
                .sourceMeta(request.sourceMeta())
                .ocrFlags(request.ocrFlags())
                .build();

        return questionRepository.save(entity);
    }

    @Override
    public QuestionResponse getQuestionById(UUID id, boolean resolveMediaUrls, UserPrincipal actor) {
        Question question = getAccessibleQuestionEntity(id, actor);
        return toResponseWithMedia(question, resolveMediaUrls);
    }

    @Override
    public QuestionResponse getQuestionByNumericId(Long numericId, boolean resolveMediaUrls, UserPrincipal actor) {
        Question question = questionRepository.findByNumericIdAndStatusNot(numericId, QuestionStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.QUESTION_NOT_FOUND,
                        "Question not found with numericId: " + numericId
                ));
        assertCanRead(question, actor);
        return toResponseWithMedia(question, resolveMediaUrls);
    }

    @Override
    public PageResponse<QuestionSummaryResponse> searchQuestions(
            String keyword,
            Long numericId,
            QuestionType type,
            String subject,
            String grade,
            QuestionDifficulty difficulty,
            Integer difficultyLevel,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            Pageable pageable,
            UserPrincipal actor
    ) {
        QuestionDifficulty effectiveDifficulty = resolveEffectiveDifficulty(difficulty, difficultyLevel);
        Set<UUID> allowedTopicIds = resolveAllowedTopicIds(topicId, includeSubTopics, educationLevel);

        Page<Question> page = questionRepository.findAll(
                QuestionSpecification.withFilters(
                        keyword,
                        numericId,
                        type,
                        subject,
                        grade,
                        effectiveDifficulty,
                        allowedTopicIds,
                        status,
                        visibility,
                        tag,
                        ownerId,
                        actor.getId(),
                        canManageAll(actor),
                        excludeIds
                ),
                pageable
        );

        Set<UUID> topicIds = page.getContent().stream()
                .map(Question::getTopicId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        return PageResponse.from(page, q -> questionMapper.toSummaryResponse(q, topicsById));
    }

    @Override
    public PageResponse<QuestionResponse> searchQuestionsDetailed(
            String keyword,
            Long numericId,
            QuestionType type,
            String subject,
            String grade,
            QuestionDifficulty difficulty,
            Integer difficultyLevel,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            boolean resolveMediaUrls,
            Pageable pageable,
            UserPrincipal actor
    ) {
        QuestionDifficulty effectiveDifficulty = resolveEffectiveDifficulty(difficulty, difficultyLevel);
        Set<UUID> allowedTopicIds = resolveAllowedTopicIds(topicId, includeSubTopics, educationLevel);

        Page<Question> page = questionRepository.findAll(
                QuestionSpecification.withFilters(
                        keyword,
                        numericId,
                        type,
                        subject,
                        grade,
                        effectiveDifficulty,
                        allowedTopicIds,
                        status,
                        visibility,
                        tag,
                        ownerId,
                        actor.getId(),
                        canManageAll(actor),
                        excludeIds
                ),
                pageable
        );

        List<Question> questions = page.getContent();
        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls && !questions.isEmpty()) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            for (Question q : questions) {
                questionMapper.collectMediaFileIds(q, fileIds);
            }
            resolvedUrls = fileIds.isEmpty() ? Map.of() : contentBlockService.resolveUrls(fileIds);
        }

        Set<UUID> topicIds = questions.stream()
                .map(Question::getTopicId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        Map<UUID, String> finalResolvedUrls = resolvedUrls;
        return PageResponse.from(page, q -> questionMapper.toResponse(q, finalResolvedUrls, topicsById));
    }

    @Override
    @Transactional
    public QuestionResponse updateQuestion(UUID id, UpdateQuestionRequest request, UserPrincipal actor) {
        Question existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);

        ValidatedQuestionData validated = questionValidator.validateAndNormalize(
                request.type(),
                request.content(),
                request.payload(),
                request.answer(),
                request.solution(),
                request.tags(),
                actor
        );

        Topic resolvedTopic = request.topicId() != null ? topicService.requireActiveTopic(request.topicId()) : null;
        String resolvedSubject = trimToNull(request.subject());
        if (resolvedSubject == null && resolvedTopic != null) {
            resolvedSubject = resolvedTopic.getSubject();
        }

        existing.setType(request.type());
        existing.setContent(validated.content());
        existing.setPayload(validated.payload());
        existing.setAnswer(validated.answer());
        existing.setSolution(validated.solution());
        existing.setDefaultPoints(request.defaultPoints());
        existing.setSubject(resolvedSubject);
        existing.setGrade(trimToNull(request.grade()));
        existing.setDifficulty(request.difficulty());
        existing.setDifficultyLevel(request.difficulty() != null ? request.difficulty().getLevel() : null);
        existing.setTopicId(resolvedTopic != null ? resolvedTopic.getId() : null);
        existing.setTags(validated.tags());
        existing.setPlainText(validated.plainText());
        if (request.status() != null) {
            existing.setStatus(resolveEditableStatus(request.status(), existing.getStatus()));
        }
        if (request.visibility() != null) {
            existing.setVisibility(request.visibility());
        }
        existing.setSourceMeta(request.sourceMeta());
        existing.setOcrFlags(request.ocrFlags());

        Question saved = questionRepository.save(existing);
        return toResponseWithMedia(saved, true);
    }

    @Override
    @Transactional
    public QuestionResponse cloneQuestion(UUID id, UserPrincipal actor) {
        Question source = getAccessibleQuestionEntity(id, actor);

        Question cloned = Question.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.QUESTION))
                .type(source.getType())
                .content(source.getContent())
                .payload(source.getPayload())
                .answer(source.getAnswer())
                .solution(source.getSolution())
                .defaultPoints(source.getDefaultPoints())
                .subject(source.getSubject())
                .grade(source.getGrade())
                .difficulty(source.getDifficulty())
                .difficultyLevel(source.getDifficultyLevel())
                .topicId(source.getTopicId())
                .tags(source.getTags() != null ? List.copyOf(source.getTags()) : List.of())
                .plainText(source.getPlainText())
                .status(QuestionStatus.DRAFT)
                .visibility(ContentVisibility.PRIVATE)
                .ownerId(actor.getId())
                .sourceMeta(source.getSourceMeta())
                .ocrFlags(source.getOcrFlags())
                .build();

        Question saved = questionRepository.save(cloned);
        return toResponseWithMedia(saved, true);
    }

    @Override
    @Transactional
    public void deleteQuestion(UUID id, UserPrincipal actor) {
        Question existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);

        for (QuestionDeletionHook hook : deletionHooks) {
            hook.assertCanDeleteQuestion(id);
        }

        existing.setStatus(QuestionStatus.DELETED);
        existing.setDeletedAt(Instant.now());
        questionRepository.save(existing);

        for (QuestionDeletionHook hook : deletionHooks) {
            hook.onQuestionDeleted(id);
        }
    }

    @Override
    public Question getAccessibleQuestionEntity(UUID id, UserPrincipal actor) {
        Question question = findNonDeletedOrThrow(id);
        assertCanRead(question, actor);
        return question;
    }

    private Question findNonDeletedOrThrow(UUID id) {
        return questionRepository.findByIdAndStatusNot(id, QuestionStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_NOT_FOUND));
    }

    private QuestionResponse toResponseWithMedia(Question question, boolean resolveMediaUrls) {
        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            questionMapper.collectMediaFileIds(question, fileIds);
            resolvedUrls = contentBlockService.resolveUrls(fileIds);
        }
        Map<UUID, TopicBriefResponse> topicsById = question.getTopicId() != null
                ? topicService.findBriefsByIds(List.of(question.getTopicId()))
                : Map.of();
        return questionMapper.toResponse(question, resolvedUrls, topicsById);
    }

    private QuestionDifficulty resolveEffectiveDifficulty(QuestionDifficulty difficulty, Integer difficultyLevel) {
        if (difficultyLevel == null) {
            return difficulty;
        }
        QuestionDifficulty fromLevel = QuestionDifficulty.fromLevel(difficultyLevel);
        if (difficulty != null && difficulty != fromLevel) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Conflicting filters: difficulty=" + difficulty + " does not match difficultyLevel=" + difficultyLevel
            );
        }
        return fromLevel;
    }

    private Set<UUID> resolveAllowedTopicIds(
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel
    ) {
        if (topicId == null && educationLevel == null) {
            return null;
        }
        Set<UUID> byTopic = topicId == null
                ? null
                : (includeSubTopics ? topicService.resolveDescendantIds(topicId) : Set.of(topicId));
        Set<UUID> byLevel = educationLevel == null
                ? null
                : topicService.findTopicIdsByEducationLevel(educationLevel);

        if (byTopic != null && byLevel != null) {
            Set<UUID> intersected = new LinkedHashSet<>(byTopic);
            intersected.retainAll(byLevel);
            return intersected;
        }
        return byTopic != null ? byTopic : byLevel;
    }

    private void assertCanRead(Question question, UserPrincipal actor) {
        if (canManageAll(actor)
                || question.getOwnerId().equals(actor.getId())
                || question.getVisibility() == ContentVisibility.PUBLIC) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this question");
    }

    private void assertCanModify(Question question, UserPrincipal actor) {
        if (canManageAll(actor) || question.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to modify this question");
    }

    private boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private QuestionStatus resolveEditableStatus(QuestionStatus requested, QuestionStatus defaultStatus) {
        if (requested == null) {
            return defaultStatus;
        }
        if (requested == QuestionStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete a question");
        }
        return requested;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
