package com.edu.exam.questiongroup.repository;

import com.edu.exam.questiongroup.entity.QuestionGroupItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository truy vấn các mục câu hỏi con của nhóm câu hỏi (tham chiếu UUID logic, No-FK).
 */
public interface QuestionGroupItemRepository extends JpaRepository<QuestionGroupItem, UUID> {

    List<QuestionGroupItem> findByGroupIdOrderByOrderIndexAsc(UUID groupId);

    List<QuestionGroupItem> findByGroupIdInOrderByGroupIdAscOrderIndexAsc(Collection<UUID> groupIds);

    List<QuestionGroupItem> findByQuestionId(UUID questionId);

    Optional<QuestionGroupItem> findByGroupIdAndQuestionId(UUID groupId, UUID questionId);

    void deleteByGroupId(UUID groupId);

    void deleteByQuestionId(UUID questionId);
}
