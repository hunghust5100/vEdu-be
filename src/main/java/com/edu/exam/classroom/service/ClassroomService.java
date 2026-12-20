package com.edu.exam.classroom.service;

import com.edu.exam.classroom.dto.AddClassroomMemberRequest;
import com.edu.exam.classroom.dto.ClassroomDetailResponse;
import com.edu.exam.classroom.dto.ClassroomMemberResponse;
import com.edu.exam.classroom.dto.ClassroomSummaryResponse;
import com.edu.exam.classroom.dto.CreateClassroomRequest;
import com.edu.exam.classroom.dto.JoinClassroomRequest;
import com.edu.exam.classroom.dto.JoinCodeResponse;
import com.edu.exam.classroom.dto.UpdateClassroomMemberRequest;
import com.edu.exam.classroom.dto.UpdateClassroomRequest;
import com.edu.exam.classroom.dto.UpdateClassroomStatusRequest;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import com.edu.exam.classroom.entity.ClassroomStatus;
import com.edu.exam.common.response.PageResponse;
import com.edu.exam.security.UserPrincipal;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

/**
 * Hợp đồng nghiệp vụ quản lý lớp học và thành viên lớp học.
 */
public interface ClassroomService {

    ClassroomDetailResponse createClassroom(CreateClassroomRequest request, UserPrincipal actor);

    PageResponse<ClassroomSummaryResponse> searchClassrooms(
            String keyword,
            String subject,
            String grade,
            String schoolYear,
            ClassroomStatus status,
            UUID ownerId,
            Pageable pageable,
            UserPrincipal actor
    );

    ClassroomDetailResponse getClassroomById(UUID id, UserPrincipal actor);

    ClassroomDetailResponse getClassroomByNumericId(Long numericId, UserPrincipal actor);

    ClassroomDetailResponse updateClassroom(UUID id, UpdateClassroomRequest request, UserPrincipal actor);

    ClassroomDetailResponse updateClassroomStatus(UUID id, UpdateClassroomStatusRequest request, UserPrincipal actor);

    JoinCodeResponse rotateJoinCode(UUID id, UserPrincipal actor);

    ClassroomMemberResponse joinClassroom(JoinClassroomRequest request, UserPrincipal actor);

    PageResponse<ClassroomMemberResponse> listMembers(
            UUID classroomId,
            String keyword,
            ClassroomMemberRole memberRole,
            ClassroomMemberStatus status,
            Pageable pageable,
            UserPrincipal actor
    );

    ClassroomMemberResponse addMember(UUID classroomId, AddClassroomMemberRequest request, UserPrincipal actor);

    ClassroomMemberResponse updateMember(
            UUID classroomId,
            UUID memberId,
            UpdateClassroomMemberRequest request,
            UserPrincipal actor
    );

    void removeMember(UUID classroomId, UUID memberId, UserPrincipal actor);

    void leaveClassroom(UUID classroomId, UserPrincipal actor);

    void deleteClassroom(UUID id, UserPrincipal actor);
}
