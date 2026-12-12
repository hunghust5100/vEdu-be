package com.edu.exam.questiongroup.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * Yêu cầu gắn thêm 1 hoặc nhiều câu hỏi con (từ ngân hàng hoặc tạo mới inline) vào nhóm câu hỏi.
 */
public record AddGroupQuestionsRequest(
        @NotEmpty(message = "Questions list must not be empty")
        List<@Valid GroupQuestionInput> questions
) {
}
