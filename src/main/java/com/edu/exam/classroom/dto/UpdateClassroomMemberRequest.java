package com.edu.exam.classroom.dto;

import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;

public record UpdateClassroomMemberRequest(
        ClassroomMemberStatus status,
        ClassroomMemberRole memberRole
) {
}
