package com.edu.exam.topic.service;

import java.util.UUID;

/**
 * Hook kiểm tra toàn vẹn tham chiếu tầng ứng dụng (No-FK) trước khi xóa mềm một Topic.
 */
public interface TopicDeletionHook {

    void assertCanDeleteTopic(UUID topicId);
}
