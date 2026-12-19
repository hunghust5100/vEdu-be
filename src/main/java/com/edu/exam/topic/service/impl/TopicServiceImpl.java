package com.edu.exam.topic.service.impl;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.CreateTopicRequest;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.dto.TopicResponse;
import com.edu.exam.topic.dto.TopicTreeNodeResponse;
import com.edu.exam.topic.dto.UpdateTopicRequest;
import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.entity.TopicStatus;
import com.edu.exam.topic.repository.TopicRepository;
import com.edu.exam.topic.repository.TopicSpecification;
import com.edu.exam.topic.service.TopicDeletionHook;
import com.edu.exam.topic.service.TopicQuestionCountProvider;
import com.edu.exam.topic.service.TopicService;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ danh mục Topic phân tầng (gộp Cấp học + Môn học + Chuyên đề / Dạng bài, No-FK).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TopicServiceImpl implements TopicService {

    public static final int MAX_TOPIC_DEPTH = 5;
    private static final int MAX_GENERATED_CODE_LENGTH = 120;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^A-Z0-9]+");

    private final TopicRepository topicRepository;
    private final List<TopicDeletionHook> deletionHooks;
    private final List<TopicQuestionCountProvider> questionCountProviders;

    @Override
    @Transactional
    public TopicResponse createTopic(CreateTopicRequest request, UserPrincipal actor) {
        String cleanSubject = requireTrimmed(request.subject(), "Subject");
        String cleanName = requireTrimmed(request.name(), "Topic name");
        Topic parent = resolveParentForCreateOrUpdate(
                null, request.parentId(), request.educationLevel(), cleanSubject, true
        );

        assertNoSiblingDuplicate(null, request.educationLevel(), cleanSubject, request.parentId(), cleanName);

        int depth = parent != null ? parent.getDepth() + 1 : 0;
        if (depth > MAX_TOPIC_DEPTH) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Topic hierarchy depth must not exceed " + MAX_TOPIC_DEPTH
            );
        }

        String resolvedCode = resolveCodeForCreate(request.code(), request.educationLevel(), cleanSubject, cleanName);
        String fullPath = buildFullPath(request.educationLevel(), cleanSubject, parent, cleanName);
        TopicStatus resolvedStatus = resolveEditableStatus(request.status(), TopicStatus.ACTIVE);

        Topic entity = Topic.builder()
                .code(resolvedCode)
                .educationLevel(request.educationLevel())
                .subject(cleanSubject)
                .name(cleanName)
                .parentId(parent != null ? parent.getId() : null)
                .depth(depth)
                .fullPath(fullPath)
                .description(trimToNull(request.description()))
                .sortOrder(request.sortOrder() != null ? request.sortOrder() : 0)
                .status(resolvedStatus)
                .ownerId(actor.getId())
                .build();

        Topic saved = topicRepository.save(entity);
        return toResponse(saved, 0L);
    }

    @Override
    @Transactional
    public TopicResponse updateTopic(UUID id, UpdateTopicRequest request, UserPrincipal actor) {
        Topic existing = findNonDeletedOrThrow(id);
        String cleanSubject = requireTrimmed(request.subject(), "Subject");
        String cleanName = requireTrimmed(request.name(), "Topic name");

        Topic parent = resolveParentForCreateOrUpdate(
                id, request.parentId(), request.educationLevel(), cleanSubject, false
        );

        assertNoSiblingDuplicate(id, request.educationLevel(), cleanSubject, request.parentId(), cleanName);

        int newDepth = parent != null ? parent.getDepth() + 1 : 0;
        int subtreeRelativeDepth = computeMaxRelativeDepth(id);
        if (newDepth + subtreeRelativeDepth > MAX_TOPIC_DEPTH) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Moving topic would cause subtree depth to exceed maximum " + MAX_TOPIC_DEPTH
            );
        }

        String resolvedCode = resolveCodeForUpdate(id, request.code(), existing.getCode());
        String newFullPath = buildFullPath(request.educationLevel(), cleanSubject, parent, cleanName);
        boolean hierarchyChanged = existing.getEducationLevel() != request.educationLevel()
                || !existing.getSubject().equals(cleanSubject)
                || !existing.getName().equals(cleanName)
                || !Objects.equals(existing.getParentId(), request.parentId());

        existing.setCode(resolvedCode);
        existing.setEducationLevel(request.educationLevel());
        existing.setSubject(cleanSubject);
        existing.setName(cleanName);
        existing.setParentId(parent != null ? parent.getId() : null);
        existing.setDepth(newDepth);
        existing.setFullPath(newFullPath);
        existing.setDescription(trimToNull(request.description()));
        if (request.sortOrder() != null) {
            existing.setSortOrder(request.sortOrder());
        }
        if (request.status() != null) {
            existing.setStatus(resolveEditableStatus(request.status(), existing.getStatus()));
        }

        Topic saved = topicRepository.save(existing);
        if (hierarchyChanged) {
            cascadeUpdateDescendants(saved);
        }

        long count = loadQuestionCountsForIds(List.of(saved.getId())).getOrDefault(saved.getId(), 0L);
        return toResponse(saved, count);
    }

    @Override
    public TopicResponse getTopicById(UUID id) {
        Topic topic = findNonDeletedOrThrow(id);
        long count = loadQuestionCountsForIds(List.of(topic.getId())).getOrDefault(topic.getId(), 0L);
        return toResponse(topic, count);
    }

    @Override
    public PageResponse<TopicResponse> searchTopics(
            String keyword,
            EducationLevel educationLevel,
            String subject,
            UUID parentId,
            Boolean rootOnly,
            TopicStatus status,
            Pageable pageable
    ) {
        Page<Topic> page = topicRepository.findAll(
                TopicSpecification.withFilters(keyword, educationLevel, subject, parentId, rootOnly, status),
                pageable
        );
        List<UUID> topicIds = page.getContent().stream().map(Topic::getId).toList();
        Map<UUID, Long> counts = topicIds.isEmpty() ? Map.of() : loadQuestionCountsForIds(topicIds);
        return PageResponse.from(page, topic -> toResponse(topic, counts.getOrDefault(topic.getId(), 0L)));
    }

    @Override
    public List<TopicTreeNodeResponse> getTopicTree(
            EducationLevel educationLevel,
            String subject,
            boolean includeArchived
    ) {
        List<Topic> all = topicRepository
                .findAllByStatusNotOrderByEducationLevelAscSubjectAscSortOrderAscNameAsc(TopicStatus.DELETED);
        String subjectFilter = trimToNull(subject);

        List<Topic> filtered = new ArrayList<>();
        Set<UUID> includedIds = new LinkedHashSet<>();
        for (Topic topic : all) {
            if (!includeArchived && topic.getStatus() != TopicStatus.ACTIVE) {
                continue;
            }
            if (educationLevel != null && topic.getEducationLevel() != educationLevel) {
                continue;
            }
            if (subjectFilter != null && !topic.getSubject().toLowerCase(Locale.ROOT)
                    .contains(subjectFilter.toLowerCase(Locale.ROOT))) {
                continue;
            }
            filtered.add(topic);
            includedIds.add(topic.getId());
        }

        Map<UUID, Long> counts = filtered.isEmpty() ? Map.of() : loadQuestionCounts();
        Map<UUID, List<Topic>> childrenByParent = new HashMap<>();
        List<Topic> roots = new ArrayList<>();

        for (Topic topic : filtered) {
            UUID pid = topic.getParentId();
            if (pid == null || !includedIds.contains(pid)) {
                roots.add(topic);
            } else {
                childrenByParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(topic);
            }
        }

        List<TopicTreeNodeResponse> tree = new ArrayList<>(roots.size());
        for (Topic root : roots) {
            tree.add(buildTreeNode(root, childrenByParent, counts));
        }
        return tree;
    }

    @Override
    public List<String> listSubjects(EducationLevel educationLevel) {
        if (educationLevel == null) {
            return topicRepository.findDistinctSubjects(TopicStatus.DELETED);
        }
        return topicRepository.findDistinctSubjectsByEducationLevel(educationLevel, TopicStatus.DELETED);
    }

    @Override
    @Transactional
    public void deleteTopic(UUID id) {
        Topic topic = findNonDeletedOrThrow(id);

        if (topicRepository.existsByParentIdAndStatusNot(id, TopicStatus.DELETED)) {
            throw new AppException(
                    ErrorCode.TOPIC_IN_USE,
                    "Cannot delete topic '" + id + "' because it still has sub-topics"
            );
        }

        for (TopicDeletionHook hook : deletionHooks) {
            hook.assertCanDeleteTopic(id);
        }

        topic.setStatus(TopicStatus.DELETED);
        topic.setDeletedAt(Instant.now());
        topicRepository.save(topic);
    }

    @Override
    public Topic requireActiveTopic(UUID topicId) {
        Topic topic = topicRepository.findByIdAndStatusNot(topicId, TopicStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.TOPIC_NOT_FOUND,
                        "Topic not found with id: " + topicId
                ));
        if (topic.getStatus() != TopicStatus.ACTIVE) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Topic '" + topicId + "' is not ACTIVE (current status: " + topic.getStatus() + ")"
            );
        }
        return topic;
    }

    @Override
    public Map<UUID, TopicBriefResponse> findBriefsByIds(Collection<UUID> topicIds) {
        if (topicIds == null || topicIds.isEmpty()) {
            return Map.of();
        }
        List<Topic> topics = topicRepository.findAllByIdInAndStatusNot(topicIds, TopicStatus.DELETED);
        Map<UUID, TopicBriefResponse> result = new LinkedHashMap<>(topics.size());
        for (Topic topic : topics) {
            result.put(topic.getId(), toBrief(topic));
        }
        return result;
    }

    @Override
    public Set<UUID> resolveDescendantIds(UUID topicId) {
        if (topicId == null) {
            return Set.of();
        }
        List<Object[]> rows = topicRepository.findSubtreeIdsWithDepth(topicId);
        if (rows == null || rows.isEmpty()) {
            return Set.of();
        }
        Set<UUID> visited = new LinkedHashSet<>(rows.size());
        for (Object[] row : rows) {
            if (row != null && row.length >= 1) {
                UUID id = parseUuidCell(row[0]);
                if (id != null) {
                    visited.add(id);
                }
            }
        }
        return visited;
    }

    @Override
    public Set<UUID> findTopicIdsByEducationLevel(EducationLevel educationLevel) {
        if (educationLevel == null) {
            return Set.of();
        }
        List<Topic> topics = topicRepository.findByEducationLevelAndStatusNot(educationLevel, TopicStatus.DELETED);
        Set<UUID> ids = new LinkedHashSet<>(topics.size());
        for (Topic topic : topics) {
            ids.add(topic.getId());
        }
        return ids;
    }

    private Topic resolveParentForCreateOrUpdate(
            UUID selfId,
            UUID parentId,
            EducationLevel level,
            String cleanSubject,
            boolean requireActiveParent
    ) {
        if (parentId == null) {
            return null;
        }
        if (selfId != null && selfId.equals(parentId)) {
            throw new AppException(ErrorCode.TOPIC_INVALID_HIERARCHY, "Topic cannot be its own parent");
        }
        Topic parent = topicRepository.findByIdAndStatusNot(parentId, TopicStatus.DELETED)
                .orElseThrow(() -> new AppException(
                        ErrorCode.TOPIC_NOT_FOUND,
                        "Parent topic not found with id: " + parentId
                ));
        if (requireActiveParent && parent.getStatus() != TopicStatus.ACTIVE) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Parent topic must be ACTIVE"
            );
        }
        if (parent.getEducationLevel() != level) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Sub-topic education level must match parent topic (" + parent.getEducationLevel() + ")"
            );
        }
        if (!parent.getSubject().equalsIgnoreCase(cleanSubject)) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Sub-topic subject must match parent topic ('" + parent.getSubject() + "')"
            );
        }
        if (selfId != null && resolveDescendantIds(selfId).contains(parentId)) {
            throw new AppException(
                    ErrorCode.TOPIC_INVALID_HIERARCHY,
                    "Cannot move topic under one of its descendants"
            );
        }
        return parent;
    }

    private void assertNoSiblingDuplicate(
            UUID excludeId,
            EducationLevel educationLevel,
            String cleanSubject,
            UUID parentId,
            String cleanName
    ) {
        List<Topic> siblings = parentId != null
                ? topicRepository.findByParentIdAndStatusNot(parentId, TopicStatus.DELETED)
                : topicRepository.findByEducationLevelAndParentIdIsNullAndStatusNot(educationLevel, TopicStatus.DELETED);

        for (Topic sibling : siblings) {
            if (excludeId != null && excludeId.equals(sibling.getId())) {
                continue;
            }
            if (sibling.getEducationLevel() == educationLevel
                    && sibling.getSubject().equalsIgnoreCase(cleanSubject)
                    && sibling.getName().equalsIgnoreCase(cleanName)) {
                throw new AppException(
                        ErrorCode.TOPIC_ALREADY_EXISTS,
                        "A topic named '" + cleanName + "' already exists at this level"
                );
            }
        }
    }

    private String resolveCodeForCreate(
            String requestedCode,
            EducationLevel level,
            String subject,
            String name
    ) {
        String cleanCode = trimToNull(requestedCode);
        if (cleanCode != null) {
            String upper = cleanCode.toUpperCase(Locale.ROOT);
            if (topicRepository.existsByCodeIgnoreCaseAndStatusNot(upper, TopicStatus.DELETED)) {
                throw new AppException(
                        ErrorCode.TOPIC_ALREADY_EXISTS,
                        "Topic code '" + upper + "' already exists"
                );
            }
            return upper;
        }

        String base = slugCode(level.name() + "_" + subject + "_" + name);
        String candidate = base;
        int suffix = 2;
        while (topicRepository.existsByCodeIgnoreCaseAndStatusNot(candidate, TopicStatus.DELETED)) {
            String suffixStr = "_" + suffix++;
            int maxBaseLen = Math.max(1, MAX_GENERATED_CODE_LENGTH - suffixStr.length());
            String truncated = base.length() > maxBaseLen ? base.substring(0, maxBaseLen) : base;
            candidate = truncated + suffixStr;
        }
        return candidate;
    }

    private String resolveCodeForUpdate(UUID selfId, String requestedCode, String currentCode) {
        String cleanCode = trimToNull(requestedCode);
        if (cleanCode == null) {
            return currentCode;
        }
        String upper = cleanCode.toUpperCase(Locale.ROOT);
        if (topicRepository.existsByCodeIgnoreCaseAndIdNotAndStatusNot(upper, selfId, TopicStatus.DELETED)) {
            throw new AppException(
                    ErrorCode.TOPIC_ALREADY_EXISTS,
                    "Topic code '" + upper + "' already exists"
            );
        }
        return upper;
    }

    private int computeMaxRelativeDepth(UUID rootId) {
        List<Object[]> rows = topicRepository.findSubtreeIdsWithDepth(rootId);
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        int maxDepth = 0;
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[1] instanceof Number depth) {
                maxDepth = Math.max(maxDepth, depth.intValue());
            }
        }
        return maxDepth;
    }

    private UUID parseUuidCell(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        if (value instanceof String str && !str.isBlank()) {
            return UUID.fromString(str.trim());
        }
        return null;
    }

    private void cascadeUpdateDescendants(Topic parent) {
        List<Topic> children = topicRepository.findByParentIdAndStatusNot(parent.getId(), TopicStatus.DELETED);
        if (children.isEmpty()) {
            return;
        }
        for (Topic child : children) {
            child.setEducationLevel(parent.getEducationLevel());
            child.setSubject(parent.getSubject());
            child.setDepth(parent.getDepth() + 1);
            child.setFullPath(buildFullPath(parent.getEducationLevel(), parent.getSubject(), parent, child.getName()));
            topicRepository.save(child);
            cascadeUpdateDescendants(child);
        }
    }

    private String buildFullPath(EducationLevel level, String subject, Topic parent, String name) {
        if (parent == null) {
            return level.getDisplayName() + " / " + subject + " / " + name;
        }
        return parent.getFullPath() + " / " + name;
    }

    private TopicTreeNodeResponse buildTreeNode(
            Topic topic,
            Map<UUID, List<Topic>> childrenByParent,
            Map<UUID, Long> counts
    ) {
        List<Topic> childEntities = childrenByParent.getOrDefault(topic.getId(), List.of());
        List<TopicTreeNodeResponse> childNodes = new ArrayList<>(childEntities.size());
        for (Topic child : childEntities) {
            childNodes.add(buildTreeNode(child, childrenByParent, counts));
        }
        return new TopicTreeNodeResponse(
                topic.getId(),
                topic.getCode(),
                topic.getEducationLevel(),
                topic.getEducationLevel().getDisplayName(),
                topic.getSubject(),
                topic.getName(),
                topic.getParentId(),
                topic.getDepth(),
                topic.getFullPath(),
                topic.getSortOrder(),
                topic.getStatus(),
                counts.getOrDefault(topic.getId(), 0L),
                childNodes
        );
    }

    private Map<UUID, Long> loadQuestionCounts() {
        Map<UUID, Long> merged = new HashMap<>();
        for (TopicQuestionCountProvider provider : questionCountProviders) {
            Map<UUID, Long> counts = provider.countActiveQuestionsByTopic();
            if (counts != null) {
                counts.forEach((topicId, count) -> merged.merge(topicId, count, Long::sum));
            }
        }
        return merged;
    }

    private Map<UUID, Long> loadQuestionCountsForIds(Collection<UUID> topicIds) {
        if (topicIds == null || topicIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> merged = new HashMap<>();
        for (TopicQuestionCountProvider provider : questionCountProviders) {
            Map<UUID, Long> counts = provider.countActiveQuestionsByTopicIds(topicIds);
            if (counts != null) {
                counts.forEach((topicId, count) -> merged.merge(topicId, count, Long::sum));
            }
        }
        return merged;
    }

    private Topic findNonDeletedOrThrow(UUID id) {
        return topicRepository.findByIdAndStatusNot(id, TopicStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.TOPIC_NOT_FOUND));
    }

    private TopicStatus resolveEditableStatus(TopicStatus requested, TopicStatus defaultStatus) {
        if (requested == null) {
            return defaultStatus;
        }
        if (requested == TopicStatus.DELETED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Use DELETE endpoint to delete a topic");
        }
        return requested;
    }

    private TopicBriefResponse toBrief(Topic topic) {
        return new TopicBriefResponse(
                topic.getId(),
                topic.getCode(),
                topic.getEducationLevel(),
                topic.getEducationLevel().getDisplayName(),
                topic.getSubject(),
                topic.getName(),
                topic.getFullPath()
        );
    }

    private TopicResponse toResponse(Topic topic, long questionCount) {
        return new TopicResponse(
                topic.getId(),
                topic.getCode(),
                topic.getEducationLevel(),
                topic.getEducationLevel().getDisplayName(),
                topic.getSubject(),
                topic.getName(),
                topic.getParentId(),
                topic.getDepth(),
                topic.getFullPath(),
                topic.getDescription(),
                topic.getSortOrder(),
                topic.getStatus(),
                questionCount,
                topic.getOwnerId(),
                topic.getVersion(),
                topic.getCreatedAt(),
                topic.getUpdatedAt()
        );
    }

    private String slugCode(String raw) {
        String replaced = raw.replace('đ', 'd').replace('Đ', 'D');
        String normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(normalized).replaceAll("");
        String upper = stripped.toUpperCase(Locale.ROOT);
        String cleaned = NON_ALNUM.matcher(upper).replaceAll("_")
                .replaceAll("^_+|_+$", "");
        if (cleaned.isEmpty()) {
            cleaned = "TOPIC";
        }
        return cleaned.length() > MAX_GENERATED_CODE_LENGTH
                ? cleaned.substring(0, MAX_GENERATED_CODE_LENGTH)
                : cleaned;
    }

    private String requireTrimmed(String value, String fieldName) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, fieldName + " must not be blank");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
