package com.edu.exam.classroom.service;

import java.util.UUID;

/**
 * Điểm mở rộng không tạo phụ thuộc vòng tròn để kiểm tra ràng buộc No-FK khi xóa mềm {@code Classroom}.
 */
public interface ClassroomDeletionHook {

    void assertCanDeleteClassroom(UUID classroomId);

    void onClassroomDeleted(UUID classroomId);
}
