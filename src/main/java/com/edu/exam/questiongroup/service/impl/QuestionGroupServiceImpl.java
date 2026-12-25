package com.edu.exam.questiongroup.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.mapper.QuestionMapper;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.question.service.QuestionService;
import com.edu.exam.questiongroup.dto.AddGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import com.edu.exam.questiongroup.dto.GroupQuestionInput;
import com.edu.exam.questiongroup.dto.QuestionGroupItemResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupResponse;
import com.edu.exam.questiongroup.dto.QuestionGroupSummaryResponse;
import com.edu.exam.questiongroup.dto.ReorderGroupQuestionsRequest;
import com.edu.exam.questiongroup.dto.UpdateQuestionGroupRequest;
import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupItemRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.questiongroup.repository.QuestionGroupSpecification;
import com.edu.exam.questiongroup.service.QuestionGroupDeletionHook;
import com.edu.exam.questiongroup.service.QuestionGroupService;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.security.rbac.Permission;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.UserRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ Nhóm câu hỏi (No-FK, hỗ trợ dual-mode chọn câu hỏi có sẵn hoặc tạo mới inline,
 * batch-load câu hỏi con và batch-resolve Presigned URL đa phương tiện).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionGroupServiceImpl implements QuestionGroupService {

    private static final int SUMMARY_PREVIEW_MAX_LENGTH = 240;

    private final QuestionGroupRepository questionGroupRepository;
    private final QuestionGroupItemRepository questionGroupItemRepository;
    private final QuestionRepository questionRepository;
    private final QuestionService questionService;
    private final QuestionMapper questionMapper;
    private final ContentBlockService contentBlockService;
    private final NumericIdGenerator numericIdGenerator;
    private final TopicService topicService;
    private final List<QuestionGroupDeletionHook> deletionHooks;

    @Override
    @Transactional
    public QuestionGroupResponse createQuestionGroup(CreateQuestionGroupRequest request, UserPrincipal actor) {
        QuestionGroup saved = createQuestionGroupEntity(request, actor);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public QuestionGroup createQuestionGroupEntity(CreateQuestionGroupRequest request, UserPrincipal actor) {
        List<ContentBlock> normalizedIntro = contentBlockService.normalizeAndValidateSingle(
                request.introduction(), true, "introduction", actor
        );
        Topic resolvedTopic = request.topicId() != null ? topicService.requireActiveTopic(request.topicId()) : null;
        String resolvedSubject = trimToNull(request.subject());
        if (resolvedSubject == null && resolvedTopic != null) {
            resolvedSubject = resolvedTopic.getSubject();
        }

        List<String> normalizedTags = normalizeTags(request.tags());
        QuestionGroupStatus resolvedStatus = resolveEditableStatus(request.status(), QuestionGroupStatus.ACTIVE);
        ContentVisibility resolvedVisibility = request.visibility() != null
                ? request.visibility()
                : ContentVisibility.PRIVATE;

        QuestionGroup group = QuestionGroup.builder()
                .numericId(numericIdGenerator.nextId(NumericIdSequence.QUESTION_GROUP))
                .label(trimToNull(request.label()))
                .title(trimToNull(request.title()))
                .introduction(normalizedIntro)
                .defaultPoints(request.defaultPoints())
                .subject(resolvedSubject)
                .grade(trimToNull(request.grade()))
                .topicId(resolvedTopic != null ? resolvedTopic.getId() : null)
                .tags(normalizedTags)
                .plainText(contentBlockService.extractPlainText(normalizedIntro))
                .status(resolvedStatus)
                .visibility(resolvedVisibility)
                .ownerId(actor.getId())
                .sourceMeta(request.sourceMeta())
                .build();

        QuestionGroup saved = questionGroupRepository.save(group);

        if (request.questions() != null && !request.questions().isEmpty()) {
            appendQuestionsInternal(saved.getId(), request.questions(), actor);
        }

        return saved;
    }

    @Override
    public QuestionGroupResponse getQuestionGroupById(UUID id, boolean resolveMediaUrls, UserPrincipal actor) {
        QuestionGroup group = getAccessibleQuestionGroupEntity(id, actor);
        return buildDetailResponse(group, resolveMediaUrls);
    }

    @Override
    public QuestionGroupResponse getQuestionGroupByNumericId(
            Long numericId,
            boolean resolveMediaUrls,
            UserPrincipal actor
    ) {
        QuestionGroup group = questionGroupRepository
                .findByNumericIdAndStatusNot(numericId, QuestionGroupStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.QUESTION_GROUP_NOT_FOUND,
                        "Question group not found with numericId: " + numericId
                ));
        assertCanRead(group, actor);
        return buildDetailResponse(group, resolveMediaUrls);
    }

    @Override
    public PageResponse<QuestionGroupSummaryResponse> searchQuestionGroups(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionGroupStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Set<UUID> allowedTopicIds = resolveAllowedTopicIds(topicId, includeSubTopics, educationLevel);

        Page<QuestionGroup> page = questionGroupRepository.findAll(
                QuestionGroupSpecification.withFilters(
                        keyword,
                        numericId,
                        subject,
                        grade,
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

        List<UUID> groupIds = page.getContent().stream().map(QuestionGroup::getId).toList();
        Map<UUID, Long> countByGroupId = groupIds.isEmpty()
                ? Map.of()
                : questionGroupItemRepository.findByGroupIdInOrderByGroupIdAscOrderIndexAsc(groupIds)
                        .stream()
                        .collect(Collectors.groupingBy(QuestionGroupItem::getGroupId, Collectors.counting()));

        Set<UUID> topicIds = page.getContent().stream()
                .map(QuestionGroup::getTopicId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        return PageResponse.from(page, group -> toSummaryResponse(
                group,
                countByGroupId.getOrDefault(group.getId(), 0L).intValue(),
                topicsById
        ));
    }

    @Override
    public PageResponse<QuestionGroupResponse> searchQuestionGroupsDetailed(
            String keyword,
            Long numericId,
            String subject,
            String grade,
            UUID topicId,
            boolean includeSubTopics,
            EducationLevel educationLevel,
            QuestionGroupStatus status,
            ContentVisibility visibility,
            String tag,
            UUID ownerId,
            Collection<UUID> excludeIds,
            boolean resolveMediaUrls,
            Pageable pageable,
            UserPrincipal actor
    ) {
        Set<UUID> allowedTopicIds = resolveAllowedTopicIds(topicId, includeSubTopics, educationLevel);

        Page<QuestionGroup> page = questionGroupRepository.findAll(
                QuestionGroupSpecification.withFilters(
                        keyword,
                        numericId,
                        subject,
                        grade,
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

        List<QuestionGroup> groups = page.getContent();
        if (groups.isEmpty()) {
            return PageResponse.from(page, g -> toDetailResponseFromBatch(g, List.of(), Map.of(), Map.of(), Map.of()));
        }

        List<UUID> groupIds = groups.stream().map(QuestionGroup::getId).toList();
        List<QuestionGroupItem> allItems = questionGroupItemRepository
                .findByGroupIdInOrderByGroupIdAscOrderIndexAsc(groupIds);
        Map<UUID, List<QuestionGroupItem>> itemsByGroupId = allItems.stream()
                .collect(Collectors.groupingBy(QuestionGroupItem::getGroupId, LinkedHashMap::new, Collectors.toList()));

        Set<UUID> questionIds = allItems.stream()
                .map(QuestionGroupItem::getQuestionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, Question> questionsById = questionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(questionIds, QuestionStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            for (QuestionGroup g : groups) {
                contentBlockService.collectFileIds(g.getIntroduction(), fileIds);
            }
            for (Question q : questionsById.values()) {
                questionMapper.collectMediaFileIds(q, fileIds);
            }
            resolvedUrls = fileIds.isEmpty() ? Map.of() : contentBlockService.resolveUrls(fileIds);
        }

        Set<UUID> topicIds = new LinkedHashSet<>();
        for (QuestionGroup g : groups) {
            if (g.getTopicId() != null) {
                topicIds.add(g.getTopicId());
            }
        }
        for (Question q : questionsById.values()) {
            if (q.getTopicId() != null) {
                topicIds.add(q.getTopicId());
            }
        }
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        Map<UUID, String> finalResolvedUrls = resolvedUrls;
        return PageResponse.from(page, group -> toDetailResponseFromBatch(
                group,
                itemsByGroupId.getOrDefault(group.getId(), List.of()),
                questionsById,
                finalResolvedUrls,
                topicsById
        ));
    }

    private QuestionGroupResponse toDetailResponseFromBatch(
            QuestionGroup group,
            List<QuestionGroupItem> items,
            Map<UUID, Question> questionsById,
            Map<UUID, String> resolvedUrls,
            Map<UUID, TopicBriefResponse> topicsById
    ) {
        List<QuestionGroupItemResponse> itemResponses = new ArrayList<>();
        for (QuestionGroupItem item : items) {
            Question question = questionsById.get(item.getQuestionId());
            if (question == null) {
                continue;
            }
            itemResponses.add(new QuestionGroupItemResponse(
                    item.getId(),
                    item.getOrderIndex(),
                    item.getPointsOverride(),
                    questionMapper.toResponse(question, resolvedUrls, topicsById)
            ));
        }

        List<ContentBlock> intro = contentBlockService.enrichMediaUrls(group.getIntroduction(), resolvedUrls);
        return new QuestionGroupResponse(
                group.getId(),
                group.getNumericId(),
                group.getLabel(),
                group.getTitle(),
                intro,
                group.getDefaultPoints(),
                group.getSubject(),
                group.getGrade(),
                group.getTopicId() != null ? topicsById.get(group.getTopicId()) : null,
                group.getTags() != null ? group.getTags() : List.of(),
                group.getStatus(),
                group.getVisibility(),
                group.getOwnerId(),
                group.getSourceMeta(),
                group.getVersion(),
                itemResponses,
                group.getCreatedAt(),
                group.getUpdatedAt()
        );
    }

    @Override
    @Transactional
    public QuestionGroupResponse updateQuestionGroup(
            UUID id,
            UpdateQuestionGroupRequest request,
            UserPrincipal actor
    ) {
        QuestionGroup existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);

        List<ContentBlock> normalizedIntro = contentBlockService.normalizeAndValidateSingle(
                request.introduction(), true, "introduction", actor
        );

        Topic resolvedTopic = request.topicId() != null ? topicService.requireActiveTopic(request.topicId()) : null;
        String resolvedSubject = trimToNull(request.subject());
        if (resolvedSubject == null && resolvedTopic != null) {
            resolvedSubject = resolvedTopic.getSubject();
        }

        existing.setLabel(trimToNull(request.label()));
        existing.setTitle(trimToNull(request.title()));
        existing.setIntroduction(normalizedIntro);
        existing.setDefaultPoints(request.defaultPoints());
        existing.setSubject(resolvedSubject);
        existing.setGrade(trimToNull(request.grade()));
        existing.setTopicId(resolvedTopic != null ? resolvedTopic.getId() : null);
        existing.setTags(normalizeTags(request.tags()));
        existing.setPlainText(contentBlockService.extractPlainText(normalizedIntro));
        if (request.status() != null) {
            existing.setStatus(resolveEditableStatus(request.status(), existing.getStatus()));
        }
        if (request.visibility() != null) {
            existing.setVisibility(request.visibility());
        }
        existing.setSourceMeta(request.sourceMeta());

        QuestionGroup saved = questionGroupRepository.save(existing);
        return buildDetailResponse(saved, true);
    }

    @Override
    @Transactional
    public QuestionGroupResponse addQuestionsToGroup(
            UUID groupId,
            AddGroupQuestionsRequest request,
            UserPrincipal actor
    ) {
        QuestionGroup group = findNonDeletedOrThrow(groupId);
        assertCanModify(group, actor);
        appendQuestionsInternal(groupId, request.questions(), actor);
        return buildDetailResponse(group, true);
    }

    @Override
    @Transactional
    public QuestionGroupResponse reorderGroupQuestions(
            UUID groupId,
            ReorderGroupQuestionsRequest request,
            UserPrincipal actor
    ) {
        QuestionGroup group = findNonDeletedOrThrow(groupId);
        assertCanModify(group, actor);

        List<QuestionGroupItem> existingItems = questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(groupId);
        Map<UUID, QuestionGroupItem> byQuestionId = existingItems.stream()
                .collect(Collectors.toMap(QuestionGroupItem::getQuestionId, Function.identity()));

        if (request.items().size() != existingItems.size()) {
            throw new AppException(
                    ErrorCode.QUESTION_GROUP_INVALID,
                    "Reorder list must contain all " + existingItems.size() + " questions in the group"
            );
        }

        Set<UUID> seen = new LinkedHashSet<>();
        for (int i = 0; i < request.items().size(); i++) {
            ReorderGroupQuestionsRequest.ItemOrder order = request.items().get(i);
            if (!seen.add(order.questionId())) {
                throw new AppException(
                        ErrorCode.QUESTION_GROUP_INVALID,
                        "Duplicate questionId '" + order.questionId() + "' in reorder request"
                );
            }
            QuestionGroupItem item = byQuestionId.get(order.questionId());
            if (item == null) {
                throw new AppException(
                        ErrorCode.QUESTION_GROUP_INVALID,
                        "Question '" + order.questionId() + "' does not belong to group '" + groupId + "'"
                );
            }
            item.setOrderIndex(i);
            item.setPointsOverride(order.pointsOverride());
        }

        questionGroupItemRepository.saveAll(existingItems);
        return buildDetailResponse(group, true);
    }

    @Override
    @Transactional
    public QuestionGroupResponse removeQuestionFromGroup(UUID groupId, UUID questionId, UserPrincipal actor) {
        QuestionGroup group = findNonDeletedOrThrow(groupId);
        assertCanModify(group, actor);

        QuestionGroupItem target = questionGroupItemRepository.findByGroupIdAndQuestionId(groupId, questionId)
                .orElseThrow(() -> new AppException(
                        ErrorCode.QUESTION_NOT_FOUND,
                        "Question '" + questionId + "' is not linked to group '" + groupId + "'"
                ));

        questionGroupItemRepository.delete(target);

        List<QuestionGroupItem> remaining = questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(groupId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setOrderIndex(i);
        }
        questionGroupItemRepository.saveAll(remaining);

        return buildDetailResponse(group, true);
    }

    @Override
    @Transactional
    public void deleteQuestionGroup(UUID id, UserPrincipal actor) {
        QuestionGroup existing = findNonDeletedOrThrow(id);
        assertCanModify(existing, actor);

        for (QuestionGroupDeletionHook hook : deletionHooks) {
            hook.assertCanDeleteQuestionGroup(id);
        }

        existing.setStatus(QuestionGroupStatus.DELETED);
        existing.setDeletedAt(Instant.now());
        questionGroupRepository.save(existing);

        for (QuestionGroupDeletionHook hook : deletionHooks) {
            hook.onQuestionGroupDeleted(id);
        }
    }

    @Override
    public QuestionGroup getAccessibleQuestionGroupEntity(UUID id, UserPrincipal actor) {
        QuestionGroup group = findNonDeletedOrThrow(id);
        assertCanRead(group, actor);
        return group;
    }

    private void appendQuestionsInternal(
            UUID groupId,
            List<GroupQuestionInput> inputs,
            UserPrincipal actor
    ) {
        List<QuestionGroupItem> currentItems = questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(groupId);
        Set<UUID> existingQuestionIds = currentItems.stream()
                .map(QuestionGroupItem::getQuestionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        int nextOrderIndex = currentItems.size();
        List<QuestionGroupItem> toSave = new ArrayList<>(inputs.size());

        for (GroupQuestionInput input : inputs) {
            boolean hasExisting = input.questionId() != null;
            boolean hasNew = input.newQuestion() != null;
            if (hasExisting == hasNew) {
                throw new AppException(
                        ErrorCode.QUESTION_GROUP_INVALID,
                        "Each group question input must specify exactly one of 'questionId' or 'newQuestion'"
                );
            }

            Question resolvedQuestion = hasExisting
                    ? questionService.getAccessibleQuestionEntity(input.questionId(), actor)
                    : questionService.createQuestionEntity(input.newQuestion(), actor);

            if (!existingQuestionIds.add(resolvedQuestion.getId())) {
                throw new AppException(
                        ErrorCode.QUESTION_GROUP_INVALID,
                        "Question '" + resolvedQuestion.getId() + "' is already in this question group"
                );
            }

            toSave.add(QuestionGroupItem.builder()
                    .groupId(groupId)
                    .questionId(resolvedQuestion.getId())
                    .orderIndex(nextOrderIndex++)
                    .pointsOverride(input.pointsOverride())
                    .build());
        }

        questionGroupItemRepository.saveAll(toSave);
    }

    private QuestionGroupResponse buildDetailResponse(QuestionGroup group, boolean resolveMediaUrls) {
        List<QuestionGroupItem> items = questionGroupItemRepository.findByGroupIdOrderByOrderIndexAsc(group.getId());
        List<UUID> questionIds = items.stream().map(QuestionGroupItem::getQuestionId).toList();

        Map<UUID, Question> questionsById = questionIds.isEmpty()
                ? Map.of()
                : questionRepository.findAllByIdInAndStatusNot(questionIds, QuestionStatus.DELETED)
                        .stream()
                        .collect(Collectors.toMap(Question::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        Map<UUID, String> resolvedUrls = Map.of();
        if (resolveMediaUrls) {
            Set<UUID> fileIds = new LinkedHashSet<>();
            contentBlockService.collectFileIds(group.getIntroduction(), fileIds);
            for (Question q : questionsById.values()) {
                questionMapper.collectMediaFileIds(q, fileIds);
            }
            resolvedUrls = contentBlockService.resolveUrls(fileIds);
        }

        Set<UUID> topicIds = new LinkedHashSet<>();
        if (group.getTopicId() != null) {
            topicIds.add(group.getTopicId());
        }
        for (Question q : questionsById.values()) {
            if (q.getTopicId() != null) {
                topicIds.add(q.getTopicId());
            }
        }
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        Map<UUID, String> finalResolvedUrls = resolvedUrls;
        List<QuestionGroupItemResponse> itemResponses = new ArrayList<>();
        for (QuestionGroupItem item : items) {
            Question question = questionsById.get(item.getQuestionId());
            if (question == null) {
                continue;
            }
            itemResponses.add(new QuestionGroupItemResponse(
                    item.getId(),
                    item.getOrderIndex(),
                    item.getPointsOverride(),
                    questionMapper.toResponse(question, finalResolvedUrls, topicsById)
            ));
        }

        List<ContentBlock> intro = contentBlockService.enrichMediaUrls(group.getIntroduction(), finalResolvedUrls);
        return new QuestionGroupResponse(
                group.getId(),
                group.getNumericId(),
                group.getLabel(),
                group.getTitle(),
                intro,
                group.getDefaultPoints(),
                group.getSubject(),
                group.getGrade(),
                group.getTopicId() != null ? topicsById.get(group.getTopicId()) : null,
                group.getTags() != null ? group.getTags() : List.of(),
                group.getStatus(),
                group.getVisibility(),
                group.getOwnerId(),
                group.getSourceMeta(),
                group.getVersion(),
                itemResponses,
                group.getCreatedAt(),
                group.getUpdatedAt()
        );
    }

    private QuestionGroupSummaryResponse toSummaryResponse(
            QuestionGroup group,
            int questionCount,
            Map<UUID, TopicBriefResponse> topicsById
    ) {
        String preview = group.getPlainText();
        if (preview != null && preview.length() > SUMMARY_PREVIEW_MAX_LENGTH) {
            preview = preview.substring(0, SUMMARY_PREVIEW_MAX_LENGTH) + "...";
        }
        return new QuestionGroupSummaryResponse(
                group.getId(),
                group.getNumericId(),
                group.getLabel(),
                group.getTitle(),
                preview != null ? preview : "",
                questionCount,
                group.getDefaultPoints(),
                group.getSubject(),
                group.getGrade(),
                group.getTopicId() != null ? topicsById.get(group.getTopicId()) : null,
                group.getTags() != null ? group.getTags() : List.of(),
                group.getStatus(),
                group.getVisibility(),
                group.getOwnerId(),
                group.getCreatedAt(),
                group.getUpdatedAt()
        );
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

    private QuestionGroup findNonDeletedOrThrow(UUID id) {
        return questionGroupRepository.findByIdAndStatusNot(id, QuestionGroupStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.QUESTION_GROUP_NOT_FOUND));
    }

    private void assertCanRead(QuestionGroup group, UserPrincipal actor) {
        if (canManageAll(actor)
                || group.getOwnerId().equals(actor.getId())
                || group.getVisibility() == ContentVisibility.PUBLIC) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to view this question group");
    }

    private void assertCanModify(QuestionGroup group, UserPrincipal actor) {
        if (canManageAll(actor) || group.getOwnerId().equals(actor.getId())) {
            return;
        }
        throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to modify this question group");
    }

    private boolean canManageAll(UserPrincipal actor) {
        if (actor.getRole() == UserRole.ADMIN) {
            return true;
        }
        return actor.getAuthorities().stream()
                .anyMatch(auth -> Permission.EXAM_MANAGE_ALL.name().equals(auth.getAuthority()));
    }

    private QuestionGroupStatus resolveEditableStatus(
            QuestionGroupStatus requested,
            QuestionGroupStatus defaultStatus
    ) {
        if (requested == null) {
            return defaultStatus;
        }
        if (requested == QuestionGroupStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete a question group");
        }
        return requested;
    }

    private List<String> normalizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return List.of();
        }
        return rawTags.stream()
                .filter(t -> t != null && !t.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
