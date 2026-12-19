package com.edu.exam.comment.repository;

import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.comment.entity.QuestionComment;
import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho luồng bình luận câu hỏi và Hộp thư hỏi đáp của Giáo viên / Admin.
 */
public final class QuestionCommentSpecification {

    private QuestionCommentSpecification() {
    }

    public static Specification<QuestionComment> forQuestionRootComments(
            UUID questionId,
            Boolean resolved,
            Boolean onlyOfficial,
            Collection<UUID> rootIdsWithOfficialReply
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("questionId"), questionId));
            predicates.add(cb.isNull(root.get("parentId")));
            predicates.add(cb.equal(root.get("status"), CommentStatus.ACTIVE));

            if (resolved != null) {
                predicates.add(cb.equal(root.get("resolved"), resolved));
            }
            if (Boolean.TRUE.equals(onlyOfficial)) {
                if (rootIdsWithOfficialReply != null && !rootIdsWithOfficialReply.isEmpty()) {
                    predicates.add(cb.or(
                            cb.isTrue(root.get("officialAnswer")),
                            root.get("id").in(rootIdsWithOfficialReply)
                    ));
                } else {
                    predicates.add(cb.isTrue(root.get("officialAnswer")));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<QuestionComment> forInboxByOwner(
            UUID ownerIdFilter,
            UUID questionIdFilter,
            Boolean resolved
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("parentId")));
            predicates.add(cb.equal(root.get("status"), CommentStatus.ACTIVE));

            if (ownerIdFilter != null) {
                Subquery<UUID> questionSubquery = query.subquery(UUID.class);
                Root<Question> questionRoot = questionSubquery.from(Question.class);
                questionSubquery.select(questionRoot.get("id"))
                        .where(
                                cb.equal(questionRoot.get("id"), root.get("questionId")),
                                cb.equal(questionRoot.get("ownerId"), ownerIdFilter),
                                cb.notEqual(questionRoot.get("status"), QuestionStatus.DELETED)
                        );
                predicates.add(cb.exists(questionSubquery));
            }
            if (questionIdFilter != null) {
                predicates.add(cb.equal(root.get("questionId"), questionIdFilter));
            }
            if (resolved != null) {
                predicates.add(cb.equal(root.get("resolved"), resolved));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<QuestionComment> forInbox(
            Collection<UUID> allowedQuestionIds,
            UUID questionIdFilter,
            Boolean resolved
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("parentId")));
            predicates.add(cb.equal(root.get("status"), CommentStatus.ACTIVE));

            if (allowedQuestionIds != null) {
                if (allowedQuestionIds.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("questionId").in(allowedQuestionIds));
                }
            }
            if (questionIdFilter != null) {
                predicates.add(cb.equal(root.get("questionId"), questionIdFilter));
            }
            if (resolved != null) {
                predicates.add(cb.equal(root.get("resolved"), resolved));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
