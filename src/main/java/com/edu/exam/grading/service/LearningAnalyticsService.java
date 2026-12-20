package com.edu.exam.grading.service;

import com.edu.exam.grading.dto.ClassroomGradebookResponse;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse;
import com.edu.exam.grading.dto.ScoreboardResponse;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;

public interface LearningAnalyticsService {

    ScoreboardResponse getScoreboard(UUID sessionId, UserPrincipal actor);

    StudentAnalyticsSummaryResponse getMySummary(UserPrincipal actor);

    ExamSessionAnalyticsResponse getExamSessionAnalytics(UUID sessionId, UserPrincipal actor);

    ClassroomGradebookResponse getClassroomGradebook(UUID classroomId, UserPrincipal actor);
}
