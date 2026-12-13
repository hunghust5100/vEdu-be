package com.edu.exam.questiongroup.service;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.questiongroup.repository.QuestionGroupRepository;
import com.edu.exam.topic.service.TopicDeletionHook;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Chặn xóa Topic nếu còn đang được gắn vào một hoặc nhiều Nhóm câu hỏi chưa bị xóa (No-FK).
 */
@Component
@RequiredArgsConstructor
public class QuestionGroupTopicDeletionHook implements TopicDeletionHook {

    private final QuestionGroupRepository questionGroupRepository;

    @Override
    public void assertCanDeleteTopic(UUID topicId) {
        if (questionGroupRepository.existsByTopicIdAndStatusNot(topicId, QuestionGroupStatus.DELETED)) {
            throw new AppException(
                    ErrorCode.TOPIC_IN_USE,
                    "Cannot delete topic '" + topicId + "' because it is referenced by one or more question groups"
            );
        }
    }
}
