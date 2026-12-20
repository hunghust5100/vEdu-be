package com.edu.exam.grading.controller;

import com.edu.exam.common.constant.AppConstants;
import com.edu.exam.common.response.ApiResponse;
import com.edu.exam.grading.dto.ClassroomGradebookResponse;
import com.edu.exam.grading.dto.ExamSessionAnalyticsResponse;
import com.edu.exam.grading.dto.ScoreboardResponse;
import com.edu.exam.grading.dto.StudentAnalyticsSummaryResponse;
import com.edu.exam.grading.service.LearningAnalyticsService;
import com.edu.exam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller bảng điểm kỳ thi, thống kê cá nhân học sinh (theo Topic / Độ khó),
 * phân tích đề thi (Item Analysis) và bảng điểm tổng hợp lớp học (Gradebook).
 */
@RestController
@RequestMapping(AppConstants.API_V1_PREFIX)
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Bảng điểm kỳ thi, thống kê học sinh, Item Analysis và Gradebook lớp học")
public class AnalyticsController {

    private final LearningAnalyticsService learningAnalyticsService;

    @GetMapping("/exam-sessions/{sessionId}/scoreboard")
    @PreAuthorize("hasAuthority('GRADING_GRADE')")
    @Operation(summary = "Bảng điểm kỳ thi tổng hợp theo ScoreAggregationPolicy")
    public ResponseEntity<ApiResponse<ScoreboardResponse>> getScoreboard(
            @PathVariable UUID sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                learningAnalyticsService.getScoreboard(sessionId, principal)
        ));
    }

    @GetMapping("/analytics/my/summary")
    @PreAuthorize("hasAuthority('ATTEMPT_READ_OWN')")
    @Operation(summary = "Thống kê cá nhân của học sinh theo Topic, mức độ khó và xu hướng điểm gần đây")
    public ResponseEntity<ApiResponse<StudentAnalyticsSummaryResponse>> getMySummary(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                learningAnalyticsService.getMySummary(principal)
        ));
    }

    @GetMapping("/analytics/exam-sessions/{sessionId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Phân bố điểm, histogram và phân tích từng câu hỏi (Item Analysis) của kỳ thi")
    public ResponseEntity<ApiResponse<ExamSessionAnalyticsResponse>> getExamSessionAnalytics(
            @PathVariable UUID sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                learningAnalyticsService.getExamSessionAnalytics(sessionId, principal)
        ));
    }

    @GetMapping("/analytics/classrooms/{classroomId}/gradebook")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Bảng điểm tổng hợp lớp học (học sinh × kỳ thi)")
    public ResponseEntity<ApiResponse<ClassroomGradebookResponse>> getClassroomGradebook(
            @PathVariable UUID classroomId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                learningAnalyticsService.getClassroomGradebook(classroomId, principal)
        ));
    }
}
