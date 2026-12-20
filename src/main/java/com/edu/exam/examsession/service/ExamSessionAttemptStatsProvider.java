package com.edu.exam.examsession.service;

import java.util.UUID;

/**
 * Port đảo chiều phụ thuộc cho {@code examsession} lấy số lượt thi & lượt đang làm dở của học sinh
 * mà không import trực tiếp {@code attempt}.
 */
public interface ExamSessionAttemptStatsProvider {

    long countStudentAttempts(UUID examSessionId, UUID studentId);

    long countTotalAttempts(UUID examSessionId);

    UUID findInProgressAttemptId(UUID examSessionId, UUID studentId);
}
