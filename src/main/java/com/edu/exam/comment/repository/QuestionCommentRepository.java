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

    @Query(
            value = """
                    SELECT * FROM (
                        SELECT qc.*,
                               ROW_NUMBER() OVER (PARTITION BY qc.parent_id ORDER BY qc.created_at DESC, qc.id DESC) AS rn
                        FROM question_comments qc
                        WHERE qc.parent_id IN (:parentIds)
                          AND qc.status = 'ACTIVE'
                    ) ranked
                    WHERE ranked.rn <= :limitPerParent
                    ORDER BY ranked.parent_id ASC, ranked.created_at ASC, ranked.id ASC
                    """,
            nativeQuery = true
    )
    List<QuestionComment> findLatestActiveRepliesByParentIds(
            @Param("parentIds") Collection<UUID> parentIds,
            @Param("limitPerParent") int limitPerParent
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
