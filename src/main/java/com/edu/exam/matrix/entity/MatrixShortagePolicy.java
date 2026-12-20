package com.edu.exam.matrix.entity;

/**
 * Chính sách xử lý khi ngân hàng câu hỏi không đủ đáp ứng số lượng yêu cầu của ma trận.
 */
public enum MatrixShortagePolicy {
    /** Mặc định: báo lỗi 409 CONFLICT nếu có bất kỳ ô nào thiếu. */
    STRICT,
    /** Lấy tối đa số mục hiện có và trả kèm cảnh báo + báo cáo chi tiết từng ô. */
    BEST_EFFORT
}
