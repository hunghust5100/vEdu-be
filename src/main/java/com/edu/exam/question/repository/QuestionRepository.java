package com.edu.exam.question.repository;

import com.edu.exam.question.entity.Question;
import com.edu.exam.question.entity.QuestionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn Ngân hàng Câu hỏi {@link Question} theo UUID, {@code numericId} và lọc động.
 */
public interface QuestionRepository
        extends JpaRepository<Question, UUID>, JpaSpecificationExecutor<Question> {

    Optional<Question> findByNumericIdAndStatusNot(Long numericId, QuestionStatus excludedStatus);

    Optional<Question> findByIdAndStatusNot(UUID id, QuestionStatus excludedStatus);

    List<Question> findAllByIdInAndStatusNot(Collection<UUID> ids, QuestionStatus excludedStatus);
}
