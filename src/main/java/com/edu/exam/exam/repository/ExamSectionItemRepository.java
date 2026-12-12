package com.edu.exam.exam.repository;

import com.edu.exam.exam.entity.ExamSectionItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository truy vấn các mục câu hỏi/nhóm câu hỏi trong thành phần đề thi (No-FK).
 */
public interface ExamSectionItemRepository extends JpaRepository<ExamSectionItem, UUID> {

    List<ExamSectionItem> findBySectionIdOrderByOrderIndexAsc(UUID sectionId);

    List<ExamSectionItem> findBySectionIdInOrderBySectionIdAscOrderIndexAsc(Collection<UUID> sectionIds);

    Optional<ExamSectionItem> findByIdAndSectionId(UUID id, UUID sectionId);

    List<ExamSectionItem> findByQuestionId(UUID questionId);

    List<ExamSectionItem> findByQuestionGroupId(UUID questionGroupId);

    List<ExamSectionItem> findByQuestionGroupIdIn(Collection<UUID> questionGroupIds);

    void deleteBySectionId(UUID sectionId);

    void deleteBySectionIdIn(Collection<UUID> sectionIds);
}
