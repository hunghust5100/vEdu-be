package com.edu.exam.exam.entity;

/**
 * Trạng thái vòng đời của đề thi (thuần về soạn thảo và quản lý đề thi, tách biệt với tổ chức thi).
 */
public enum ExamStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED,
    DELETED
}
