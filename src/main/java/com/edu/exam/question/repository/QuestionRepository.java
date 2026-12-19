package com.edu.exam.question.repository;

import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository truy vấn Ngân hàng Câu hỏi {@link Question} theo UUID, {@code numericId} và lọc động.
 */
public interface QuestionRepository
        extends JpaRepository<Question, UUID>, JpaSpecificationExecutor<Question> {

    Optional<Question> findByNumericIdAndStatusNot(Long numericId, QuestionStatus excludedStatus);

    Optional<Question> findByIdAndStatusNot(UUID id, QuestionStatus excludedStatus);

    List<Question> findAllByIdInAndStatusNot(Collection<UUID> ids, QuestionStatus excludedStatus);

    boolean existsByTopicIdAndStatusNot(UUID topicId, QuestionStatus excludedStatus);

    @Query("SELECT q.topicId, COUNT(q) FROM Question q WHERE q.topicId IS NOT NULL AND q.status <> :excluded GROUP BY q.topicId")
    List<Object[]> countGroupedByTopicId(@Param("excluded") QuestionStatus excluded);

    @Query("SELECT q.topicId, COUNT(q) FROM Question q WHERE q.topicId IN :topicIds AND q.status <> :excluded GROUP BY q.topicId")
    List<Object[]> countGroupedByTopicIdIn(
            @Param("topicIds") Collection<UUID> topicIds,
            @Param("excluded") QuestionStatus excluded
    );

    @Query("SELECT q.id FROM Question q WHERE q.ownerId = :ownerId AND q.status <> :excluded")
    List<UUID> findIdsByOwnerIdAndStatusNot(
            @Param("ownerId") UUID ownerId,
            @Param("excluded") QuestionStatus excluded
    );
}
