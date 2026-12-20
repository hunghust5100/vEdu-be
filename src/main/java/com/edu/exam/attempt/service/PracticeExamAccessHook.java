package com.edu.exam.attempt.service;

import java.util.UUID;

/**
 * Port cho phép học sinh luyện tập đề {@code PRIVATE + PUBLISHED} được gắn trong bài học thuộc lớp học mình tham gia.
 */
public interface PracticeExamAccessHook {

    boolean canStudentPracticeExam(UUID examId, UUID studentId, UUID lessonId);
}
