package com.edu.exam.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * Yêu cầu thêm hàng loạt mục (chọn nhiều câu hỏi/nhóm từ ngân hàng hoặc tạo mới inline) vào một phần đề thi.
 */
public record AddExamSectionItemsBatchRequest(
        @NotEmpty(message = "Items list must not be empty")
        List<@Valid ExamSectionItemInput> items
) {
}
