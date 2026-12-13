package com.edu.exam.topic.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Cấp học / bậc đào tạo dùng để phân loại chuyên đề (Topic).
 */
@Getter
@RequiredArgsConstructor
public enum EducationLevel {
    TIEU_HOC("Tiểu học"),
    THCS("THCS"),
    THPT("THPT"),
    DAI_HOC("Đại học"),
    CHUNG_CHI("Chứng chỉ"),
    OTHER("Khác");

    private final String displayName;
}
