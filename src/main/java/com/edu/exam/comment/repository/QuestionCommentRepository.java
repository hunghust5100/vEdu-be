package com.edu.exam.comment.repository;

import com.edu.exam.comment.entity.CommentStatus;
import com.edu.exam.comment.entity.QuestionComment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository truy vấn bình luận hỏi đáp câu hỏi {@link QuestionComment} (tuyệt đối không dùng khóa ngoại).
 */
public interface QuestionCommentRepository
        extends JpaRepository<QuestionComment, UUID>, JpaSpecificationExecutor<QuestionComment> {

    Optional<QuestionComment> findByIdAndQuestionIdAndStatusNot(
            UUID id,
            UUID questionId,
            CommentStatus excludedStatus
    );

    Page<QuestionComment> findByQuestionIdAndParentIdAndStatusOrderByCreatedAtAsc(
            UUID questionId,
            UUID parentId,
            CommentStatus status,
            Pageable pageable
    );

    List<QuestionComment> findByParentIdInAndStatusOrderByCreatedAtAsc(
            Collection<UUID> parentIds,
            CommentStatus status
    );

    List<QuestionComment> findByParentIdAndStatusNot(UUID parentId, CommentStatus excludedStatus);

    @Query("""
            SELECT DISTINCT c.parentId FROM QuestionComment c
            WHERE c.questionId = :questionId
              AND c.parentId IS NOT NULL
              AND c.status = com.edu.exam.comment.entity.CommentStatus.ACTIVE
              AND c.officialAnswer = true
            """)
    List<UUID> findDistinctParentIdsWithOfficialReply(@Param("questionId") UUID questionId);
}
