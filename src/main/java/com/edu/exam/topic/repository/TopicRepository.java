package com.edu.exam.topic.repository;

import com.edu.exam.topic.entity.EducationLevel;
import com.edu.exam.topic.entity.Topic;
import com.edu.exam.topic.entity.TopicStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository truy vấn danh mục Topic phân tầng (tuyệt đối không dùng khóa ngoại).
 */
public interface TopicRepository extends JpaRepository<Topic, UUID>, JpaSpecificationExecutor<Topic> {

    Optional<Topic> findByIdAndStatusNot(UUID id, TopicStatus excludedStatus);

    List<Topic> findAllByIdInAndStatusNot(Collection<UUID> ids, TopicStatus excludedStatus);

    List<Topic> findAllByStatusNotOrderByEducationLevelAscSubjectAscSortOrderAscNameAsc(TopicStatus excludedStatus);

    List<Topic> findByParentIdAndStatusNot(UUID parentId, TopicStatus excludedStatus);

    List<Topic> findByEducationLevelAndParentIdIsNullAndStatusNot(
            EducationLevel educationLevel,
            TopicStatus excludedStatus
    );

    boolean existsByParentIdAndStatusNot(UUID parentId, TopicStatus excludedStatus);

    boolean existsByCodeIgnoreCaseAndStatusNot(String code, TopicStatus excludedStatus);

    boolean existsByCodeIgnoreCaseAndIdNotAndStatusNot(String code, UUID id, TopicStatus excludedStatus);

    List<Topic> findByEducationLevelAndStatusNot(EducationLevel educationLevel, TopicStatus excludedStatus);

    @Query("SELECT DISTINCT t.subject FROM Topic t WHERE t.status <> :excluded ORDER BY t.subject ASC")
    List<String> findDistinctSubjects(@Param("excluded") TopicStatus excluded);

    @Query("SELECT DISTINCT t.subject FROM Topic t WHERE t.status <> :excluded AND t.educationLevel = :level ORDER BY t.subject ASC")
    List<String> findDistinctSubjectsByEducationLevel(
            @Param("level") EducationLevel level,
            @Param("excluded") TopicStatus excluded
    );

    @Query(
            value = """
                    WITH RECURSIVE subtree AS (
                        SELECT id, 0 AS rel_depth
                        FROM topics
                        WHERE id = :rootId AND status <> 'DELETED'
                        UNION ALL
                        SELECT t.id, s.rel_depth + 1
                        FROM topics t
                        INNER JOIN subtree s ON t.parent_id = s.id
                        WHERE t.status <> 'DELETED' AND s.rel_depth < 10
                    )
                    SELECT id, rel_depth FROM subtree
                    """,
            nativeQuery = true
    )
    List<Object[]> findSubtreeIdsWithDepth(@Param("rootId") UUID rootId);
}
