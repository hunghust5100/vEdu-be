package com.edu.exam.comment.service.impl;

import com.edu.exam.comment.dto.CommentAuthorResponse;
import com.edu.exam.comment.dto.CommentInboxItemResponse;
import com.edu.exam.comment.dto.CreateQuestionCommentRequest;
import com.edu.exam.comment.dto.QuestionCommentResponse;
import com.edu.exam.comment.dto.ToggleCommentFlagRequest;
import com.edu.exam.comment.dto.UpdateQuestionCommentRequest;
import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.comment.entity.QuestionComment;
import com.edu.exam.comment.repository.QuestionCommentRepository;
import com.edu.exam.comment.repository.QuestionCommentSpecification;
import com.edu.exam.comment.service.QuestionCommentAccessChecker;
import com.edu.exam.comment.service.QuestionCommentService;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.topic.dto.TopicBriefResponse;
import com.edu.exam.topic.service.TopicService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ hỏi đáp / bình luận theo câu hỏi (thread 2 cấp, ảnh đính kèm,
 * câu trả lời chính thức của Giáo viên, trạng thái đã giải đáp/ghim và hộp thư chưa trả lời).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionCommentServiceImpl implements QuestionCommentService {

    private static final int MAX_IMAGE_ATTACHMENTS = 5;
    private static final int MAX_PREVIEW_REPLIES = 10;
    private static final int INBOX_QUESTION_PREVIEW_MAX = 180;

    private final QuestionCommentRepository commentRepository;
    private final QuestionCommentAccessChecker accessChecker;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;
    private final ContentBlockService contentBlockService;
    private final TopicService topicService;

    @Override
    @Transactional
    public QuestionCommentResponse createComment(
            UUID questionId,
            CreateQuestionCommentRequest request,
            UserPrincipal actor
    ) {
        accessChecker.assertCanAccessQuestionForComments(questionId, actor);

        List<ContentBlock> normalizedAttachments = validateAndNormalizeImageAttachments(request.attachments(), actor);

        QuestionComment parentRoot = null;
        if (request.parentId() != null) {
            QuestionComment requestedParent = commentRepository
                    .findByIdAndQuestionIdAndStatusNot(request.parentId(), questionId, CommentStatus.DELETED)
                    .orElseThrow(() -> new AppException(
                            ErrorCode.COMMENT_INVALID_PARENT,
                            "Parent comment not found on this question"
                    ));
            if (requestedParent.getStatus() != CommentStatus.ACTIVE) {
                throw new AppException(ErrorCode.COMMENT_INVALID_PARENT, "Parent comment is not active");
            }
            if (requestedParent.getParentId() != null) {
                parentRoot = commentRepository
                        .findByIdAndQuestionIdAndStatusNot(
                                requestedParent.getParentId(), questionId, CommentStatus.DELETED
                        )
                        .orElseThrow(() -> new AppException(
                                ErrorCode.COMMENT_INVALID_PARENT,
                                "Root parent comment not found"
                        ));
                if (parentRoot.getStatus() != CommentStatus.ACTIVE) {
                    throw new AppException(ErrorCode.COMMENT_INVALID_PARENT, "Root parent comment is not active");
                }
            } else {
                parentRoot = requestedParent;
            }
        }

        boolean isModerator = isTeacherOrAdmin(actor);
        if (!isModerator && Boolean.TRUE.equals(request.officialAnswer())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Only teachers or admins can mark an official answer");
        }
        boolean officialAnswer = isModerator && (
                request.officialAnswer() != null ? request.officialAnswer() : parentRoot != null
        );

        QuestionComment entity = QuestionComment.builder()
                .questionId(questionId)
                .parentId(parentRoot != null ? parentRoot.getId() : null)
                .authorId(actor.getId())
                .authorRole(actor.getRole())
                .content(request.content().trim())
                .attachments(normalizedAttachments)
                .officialAnswer(officialAnswer)
                .resolved(false)
                .pinned(false)
                .replyCount(0)
                .status(CommentStatus.ACTIVE)
                .build();

        QuestionComment saved = commentRepository.save(entity);

        if (parentRoot != null) {
            parentRoot.setReplyCount(parentRoot.getReplyCount() + 1);
            boolean shouldMarkResolved = isModerator && (
                    Boolean.TRUE.equals(request.markResolved())
                            || (request.markResolved() == null && officialAnswer)
            );
            if (shouldMarkResolved) {
                parentRoot.setResolved(true);
            }
            commentRepository.save(parentRoot);
        }

        Map<UUID, User> users = loadUsers(List.of(saved));
        Map<UUID, String> urls = resolveAttachmentUrls(List.of(saved));
        return toResponse(saved, List.of(), users, urls);
    }

    @Override
    public PageResponse<QuestionCommentResponse> listQuestionComments(
            UUID questionId,
            Boolean resolved,
            Boolean onlyOfficial,
            int previewReplyLimit,
            Pageable pageable,
            UserPrincipal actor
    ) {
        accessChecker.assertCanAccessQuestionForComments(questionId, actor);

        List<UUID> rootIdsWithOfficial = Boolean.TRUE.equals(onlyOfficial)
                ? commentRepository.findDistinctParentIdsWithOfficialReply(questionId)
                : List.of();

        Sort effectiveSort = Sort.by(Sort.Order.desc("pinned")).and(pageable.getSort());
        Pageable sortedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), effectiveSort);

        Page<QuestionComment> page = commentRepository.findAll(
                QuestionCommentSpecification.forQuestionRootComments(
                        questionId, resolved, onlyOfficial, rootIdsWithOfficial
                ),
                sortedPageable
        );

        List<QuestionComment> roots = page.getContent();
        if (roots.isEmpty()) {
            return PageResponse.from(page, c -> null);
        }

        int safePreviewLimit = Math.clamp(previewReplyLimit, 0, MAX_PREVIEW_REPLIES);
        List<UUID> rootIds = roots.stream().map(QuestionComment::getId).toList();
        Map<UUID, List<QuestionComment>> repliesByParent = safePreviewLimit == 0
                ? Map.of()
                : commentRepository.findByParentIdInAndStatusOrderByCreatedAtAsc(rootIds, CommentStatus.ACTIVE)
                        .stream()
                        .collect(Collectors.groupingBy(QuestionComment::getParentId));

        List<QuestionComment> allCommentsForBatch = new ArrayList<>(roots);
        Map<UUID, List<QuestionComment>> previewMap = new HashMap<>(roots.size());
        for (UUID rootId : rootIds) {
            List<QuestionComment> allReplies = repliesByParent.getOrDefault(rootId, List.of());
            List<QuestionComment> sliced = safePreviewLimit > 0 && allReplies.size() > safePreviewLimit
                    ? allReplies.subList(allReplies.size() - safePreviewLimit, allReplies.size())
                    : (safePreviewLimit == 0 ? List.of() : allReplies);
            previewMap.put(rootId, sliced);
            allCommentsForBatch.addAll(sliced);
        }

        Map<UUID, User> users = loadUsers(allCommentsForBatch);
        Map<UUID, String> urls = resolveAttachmentUrls(allCommentsForBatch);

        return PageResponse.from(page, root -> {
            List<QuestionCommentResponse> previewResponses = previewMap.getOrDefault(root.getId(), List.of())
                    .stream()
                    .map(reply -> toResponse(reply, List.of(), users, urls))
                    .toList();
            return toResponse(root, previewResponses, users, urls);
        });
    }

    @Override
    public PageResponse<QuestionCommentResponse> listCommentReplies(
            UUID questionId,
            UUID commentId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        accessChecker.assertCanAccessQuestionForComments(questionId, actor);

        QuestionComment root = findNonDeletedComment(questionId, commentId);
        if (root.getParentId() != null) {
            throw new AppException(ErrorCode.COMMENT_INVALID_PARENT, "Specified comment is not a root thread");
        }

        Page<QuestionComment> page = commentRepository.findByQuestionIdAndParentIdAndStatusOrderByCreatedAtAsc(
                questionId, commentId, CommentStatus.ACTIVE, pageable
        );
        List<QuestionComment> replies = page.getContent();
        Map<UUID, User> users = loadUsers(replies);
        Map<UUID, String> urls = resolveAttachmentUrls(replies);

        return PageResponse.from(page, reply -> toResponse(reply, List.of(), users, urls));
    }

    @Override
    @Transactional
    public QuestionCommentResponse updateComment(
            UUID questionId,
            UUID commentId,
            UpdateQuestionCommentRequest request,
            UserPrincipal actor
    ) {
        accessChecker.assertCanAccessQuestionForComments(questionId, actor);
        QuestionComment comment = findNonDeletedComment(questionId, commentId);
        if (comment.getStatus() != CommentStatus.ACTIVE) {
            throw new AppException(ErrorCode.COMMENT_INVALID_STATE, "Only active comments can be updated");
        }
        if (!comment.getAuthorId().equals(actor.getId()) && actor.getRole() != UserRole.ADMIN) {
            throw new AppException(ErrorCode.FORBIDDEN, "You can only edit your own comments");
        }

        List<ContentBlock> normalizedAttachments = validateAndNormalizeImageAttachments(request.attachments(), actor);
        comment.setContent(request.content().trim());
        comment.setAttachments(normalizedAttachments);
        comment.setEditedAt(Instant.now());

        QuestionComment saved = commentRepository.save(comment);
        Map<UUID, User> users = loadUsers(List.of(saved));
        Map<UUID, String> urls = resolveAttachmentUrls(List.of(saved));
        return toResponse(saved, List.of(), users, urls);
    }

    @Override
    @Transactional
    public void deleteComment(UUID questionId, UUID commentId, UserPrincipal actor) {
        Question question = accessChecker.assertCanAccessQuestionForComments(questionId, actor);
        QuestionComment comment = findNonDeletedComment(questionId, commentId);

        boolean canDelete = accessChecker.canManageAll(actor)
                || comment.getAuthorId().equals(actor.getId())
                || question.getOwnerId().equals(actor.getId());
        if (!canDelete) {
            throw new AppException(ErrorCode.FORBIDDEN, "You do not have permission to delete this comment");
        }

        Instant now = Instant.now();
        comment.setStatus(CommentStatus.DELETED);
        comment.setDeletedAt(now);
        commentRepository.save(comment);

        if (comment.getParentId() == null) {
            List<QuestionComment> replies = commentRepository
                    .findByParentIdAndStatusNot(comment.getId(), CommentStatus.DELETED);
            if (!replies.isEmpty()) {
                for (QuestionComment reply : replies) {
                    reply.setStatus(CommentStatus.DELETED);
                    reply.setDeletedAt(now);
                }
                commentRepository.saveAll(replies);
            }
        } else {
            commentRepository.findByIdAndQuestionIdAndStatusNot(
                    comment.getParentId(), questionId, CommentStatus.DELETED
            ).ifPresent(parent -> {
                parent.setReplyCount(Math.max(0, parent.getReplyCount() - 1));
                commentRepository.save(parent);
            });
        }
    }

    @Override
    @Transactional
    public QuestionCommentResponse togglePin(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    ) {
        Question question = accessChecker.assertCanAccessQuestionForComments(questionId, actor);
        if (!accessChecker.canManageAll(actor) && !question.getOwnerId().equals(actor.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Only the question owner or ADMIN can pin comments");
        }

        QuestionComment comment = findActiveRootComment(questionId, commentId);
        comment.setPinned(Boolean.TRUE.equals(request.value()));
        QuestionComment saved = commentRepository.save(comment);

        Map<UUID, User> users = loadUsers(List.of(saved));
        Map<UUID, String> urls = resolveAttachmentUrls(List.of(saved));
        return toResponse(saved, List.of(), users, urls);
    }

    @Override
    @Transactional
    public QuestionCommentResponse toggleResolve(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    ) {
        Question question = accessChecker.assertCanAccessQuestionForComments(questionId, actor);
        QuestionComment comment = findActiveRootComment(questionId, commentId);

        boolean canResolve = accessChecker.canManageAll(actor)
                || question.getOwnerId().equals(actor.getId())
                || comment.getAuthorId().equals(actor.getId());
        if (!canResolve) {
            throw new AppException(
                    ErrorCode.FORBIDDEN,
                    "Only the thread author, question owner, or ADMIN can change resolved status"
            );
        }

        comment.setResolved(Boolean.TRUE.equals(request.value()));
        QuestionComment saved = commentRepository.save(comment);

        Map<UUID, User> users = loadUsers(List.of(saved));
        Map<UUID, String> urls = resolveAttachmentUrls(List.of(saved));
        return toResponse(saved, List.of(), users, urls);
    }

    @Override
    @Transactional
    public QuestionCommentResponse toggleOfficial(
            UUID questionId,
            UUID commentId,
            ToggleCommentFlagRequest request,
            UserPrincipal actor
    ) {
        Question question = accessChecker.assertCanAccessQuestionForComments(questionId, actor);
        QuestionComment comment = findNonDeletedComment(questionId, commentId);
        if (comment.getStatus() != CommentStatus.ACTIVE) {
            throw new AppException(ErrorCode.COMMENT_INVALID_STATE, "Only active comments can be updated");
        }

        boolean canMarkOfficial = accessChecker.canManageAll(actor)
                || question.getOwnerId().equals(actor.getId())
                || (actor.getRole() == UserRole.TEACHER && comment.getAuthorId().equals(actor.getId()));
        if (!canMarkOfficial) {
            throw new AppException(
                    ErrorCode.FORBIDDEN,
                    "Only the question owner, answering teacher, or ADMIN can toggle official answer"
            );
        }

        comment.setOfficialAnswer(Boolean.TRUE.equals(request.value()));
        QuestionComment saved = commentRepository.save(comment);

        Map<UUID, User> users = loadUsers(List.of(saved));
        Map<UUID, String> urls = resolveAttachmentUrls(List.of(saved));
        return toResponse(saved, List.of(), users, urls);
    }

    @Override
    public PageResponse<CommentInboxItemResponse> listInbox(
            Boolean resolved,
            UUID questionId,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    ) {
        List<UUID> allowedQuestionIds = null;
        if (!accessChecker.canManageAll(actor)) {
            allowedQuestionIds = questionRepository.findIdsByOwnerIdAndStatusNot(
                    actor.getId(), QuestionStatus.DELETED
            );
            if (allowedQuestionIds.isEmpty()) {
                return PageResponse.<CommentInboxItemResponse>builder()
                        .items(List.of())
                        .page(pageable.getPageNumber())
                        .size(pageable.getPageSize())
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(pageable.getPageNumber() > 0)
                        .build();
            }
        } else if (ownerId != null) {
            allowedQuestionIds = questionRepository.findIdsByOwnerIdAndStatusNot(ownerId, QuestionStatus.DELETED);
            if (allowedQuestionIds.isEmpty()) {
                return PageResponse.<CommentInboxItemResponse>builder()
                        .items(List.of())
                        .page(pageable.getPageNumber())
                        .size(pageable.getPageSize())
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(pageable.getPageNumber() > 0)
                        .build();
            }
        }

        Page<QuestionComment> page = commentRepository.findAll(
                QuestionCommentSpecification.forInbox(allowedQuestionIds, questionId, resolved),
                pageable
        );
        List<QuestionComment> comments = page.getContent();
        if (comments.isEmpty()) {
            return PageResponse.from(page, c -> null);
        }

        Set<UUID> qIds = comments.stream().map(QuestionComment::getQuestionId).collect(Collectors.toSet());
        Map<UUID, Question> questionsById = questionRepository.findAllByIdInAndStatusNot(qIds, QuestionStatus.DELETED)
                .stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));

        Set<UUID> topicIds = questionsById.values().stream()
                .map(Question::getTopicId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, TopicBriefResponse> topicsById = topicIds.isEmpty()
                ? Map.of()
                : topicService.findBriefsByIds(topicIds);

        Map<UUID, User> users = loadUsers(comments);
        Map<UUID, String> urls = resolveAttachmentUrls(comments);

        return PageResponse.from(page, comment -> {
            Question q = questionsById.get(comment.getQuestionId());
            TopicBriefResponse topic = (q != null && q.getTopicId() != null)
                    ? topicsById.get(q.getTopicId())
                    : null;
            String preview = q != null && q.getPlainText() != null ? q.getPlainText() : "";
            if (preview.length() > INBOX_QUESTION_PREVIEW_MAX) {
                preview = preview.substring(0, INBOX_QUESTION_PREVIEW_MAX) + "...";
            }
            return new CommentInboxItemResponse(
                    comment.getId(),
                    comment.getQuestionId(),
                    q != null ? q.getNumericId() : null,
                    preview,
                    topic != null ? topic.fullPath() : null,
                    toAuthorResponse(comment, users),
                    comment.getContent(),
                    enrichAttachments(comment.getAttachments(), urls),
                    comment.isResolved(),
                    comment.isPinned(),
                    comment.getReplyCount(),
                    comment.getCreatedAt(),
                    comment.getUpdatedAt()
            );
        });
    }

    private QuestionComment findNonDeletedComment(UUID questionId, UUID commentId) {
        return commentRepository.findByIdAndQuestionIdAndStatusNot(commentId, questionId, CommentStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.COMMENT_NOT_FOUND));
    }

    private QuestionComment findActiveRootComment(UUID questionId, UUID commentId) {
        QuestionComment comment = findNonDeletedComment(questionId, commentId);
        if (comment.getStatus() != CommentStatus.ACTIVE || comment.getParentId() != null) {
            throw new AppException(
                    ErrorCode.COMMENT_INVALID_STATE,
                    "Operation is only allowed on active root question comment threads"
            );
        }
        return comment;
    }

    private List<ContentBlock> validateAndNormalizeImageAttachments(
            List<ContentBlock> attachments,
            UserPrincipal actor
    ) {
        if (attachments == null || attachments.isEmpty()) {
            return List.of();
        }
        if (attachments.size() > MAX_IMAGE_ATTACHMENTS) {
            throw new AppException(
                    ErrorCode.CONTENT_INVALID,
                    "A comment may contain at most " + MAX_IMAGE_ATTACHMENTS + " image attachments"
            );
        }
        for (ContentBlock block : attachments) {
            if (!(block instanceof ContentBlock.ImageBlock img) || img.fileId() == null) {
                throw new AppException(
                        ErrorCode.CONTENT_INVALID,
                        "Comment attachments only support uploaded image blocks with fileId"
                );
            }
        }
        return contentBlockService.normalizeAndValidateSingle(attachments, false, "attachments", actor);
    }

    private Map<UUID, User> loadUsers(Collection<QuestionComment> comments) {
        Set<UUID> authorIds = comments.stream()
                .map(QuestionComment::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (authorIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, User> map = new LinkedHashMap<>();
        userRepository.findAllById(authorIds).forEach(u -> map.put(u.getId(), u));
        return map;
    }

    private Map<UUID, String> resolveAttachmentUrls(Collection<QuestionComment> comments) {
        Set<UUID> fileIds = new LinkedHashSet<>();
        for (QuestionComment comment : comments) {
            if (comment.getAttachments() != null && !comment.getAttachments().isEmpty()) {
                contentBlockService.collectFileIds(comment.getAttachments(), fileIds);
            }
        }
        if (fileIds.isEmpty()) {
            return Map.of();
        }
        return contentBlockService.resolveUrls(fileIds);
    }

    private List<ContentBlock> enrichAttachments(List<ContentBlock> attachments, Map<UUID, String> urls) {
        if (attachments == null || attachments.isEmpty()) {
            return List.of();
        }
        return contentBlockService.enrichMediaUrls(attachments, urls);
    }

    private CommentAuthorResponse toAuthorResponse(QuestionComment comment, Map<UUID, User> users) {
        User user = users.get(comment.getAuthorId());
        if (user == null) {
            return new CommentAuthorResponse(comment.getAuthorId(), "Unknown User", null, comment.getAuthorRole());
        }
        return new CommentAuthorResponse(user.getId(), user.getFullName(), user.getAvatarUrl(), user.getRole());
    }

    private QuestionCommentResponse toResponse(
            QuestionComment comment,
            List<QuestionCommentResponse> previewReplies,
            Map<UUID, User> users,
            Map<UUID, String> urls
    ) {
        return new QuestionCommentResponse(
                comment.getId(),
                comment.getQuestionId(),
                comment.getParentId(),
                toAuthorResponse(comment, users),
                comment.getContent(),
                enrichAttachments(comment.getAttachments(), urls),
                comment.isOfficialAnswer(),
                comment.isResolved(),
                comment.isPinned(),
                comment.getReplyCount(),
                previewReplies != null ? previewReplies : List.of(),
                comment.getStatus(),
                comment.getEditedAt(),
                comment.getCreatedAt(),
                comment.getUpdatedAt()
        );
    }

    private boolean isTeacherOrAdmin(UserPrincipal actor) {
        return actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.TEACHER;
    }
}
