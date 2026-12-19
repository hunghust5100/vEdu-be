package com.edu.exam.topic.service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Nhà cung cấp thống kê số lượng câu hỏi đang hoạt động gắn với từng {@code topicId} (No-FK).
 */
public interface TopicQuestionCountProvider {

    Map<UUID, Long> countActiveQuestionsByTopic();

    default Map<UUID, Long> countActiveQuestionsByTopicIds(Collection<UUID> topicIds) {
        return countActiveQuestionsByTopic();
    }
}
