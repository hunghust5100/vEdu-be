package com.edu.exam.questiongroup.repository;

import com.edu.exam.questiongroup.entity.QuestionGroup;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn Nhóm câu hỏi {@link QuestionGroup} theo UUID, {@code numericId} và lọc động.
 */
public interface QuestionGroupRepository
        extends JpaRepository<QuestionGroup, UUID>, JpaSpecificationExecutor<QuestionGroup> {

    Optional<QuestionGroup> findByIdAndStatusNot(UUID id, QuestionGroupStatus excludedStatus);

    Optional<QuestionGroup> findByNumericIdAndStatusNot(Long numericId, QuestionGroupStatus excludedStatus);

    List<QuestionGroup> findAllByIdInAndStatusNot(Collection<UUID> ids, QuestionGroupStatus excludedStatus);

    boolean existsByTopicIdAndStatusNot(UUID topicId, QuestionGroupStatus excludedStatus);
}
