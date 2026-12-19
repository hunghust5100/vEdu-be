package com.edu.exam.question.service;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.repository.QuestionRepository;
import com.edu.exam.topic.service.TopicDeletionHook;
import com.edu.exam.topic.service.TopicQuestionCountProvider;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Tích hợp No-FK giữa {@code question} và {@code topic}:
 * chặn xóa Topic nếu đang được câu hỏi sử dụng và cung cấp thống kê số câu hỏi theo Topic.
 */
@Component
@RequiredArgsConstructor
public class QuestionTopicIntegration implements TopicDeletionHook, TopicQuestionCountProvider {

    private final QuestionRepository questionRepository;

    @Override
    public void assertCanDeleteTopic(UUID topicId) {
        if (questionRepository.existsByTopicIdAndStatusNot(topicId, QuestionStatus.DELETED)) {
            throw new AppException(
                    ErrorCode.TOPIC_IN_USE,
                    "Cannot delete topic '" + topicId + "' because it is referenced by one or more questions"
            );
        }
    }

    @Override
    public Map<UUID, Long> countActiveQuestionsByTopic() {
        List<Object[]> rows = questionRepository.countGroupedByTopicId(QuestionStatus.DELETED);
        return toCountMap(rows);
    }

    @Override
    public Map<UUID, Long> countActiveQuestionsByTopicIds(Collection<UUID> topicIds) {
        if (topicIds == null || topicIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = questionRepository.countGroupedByTopicIdIn(topicIds, QuestionStatus.DELETED);
        return toCountMap(rows);
    }

    private Map<UUID, Long> toCountMap(List<Object[]> rows) {
        Map<UUID, Long> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] instanceof UUID topicId && row[1] instanceof Number count) {
                result.put(topicId, count.longValue());
            }
        }
        return result;
    }
}
