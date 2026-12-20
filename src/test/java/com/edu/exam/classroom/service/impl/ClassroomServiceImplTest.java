package com.edu.exam.classroom.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.classroom.dto.AddClassroomMemberRequest;
import com.edu.exam.classroom.dto.CreateClassroomRequest;
import com.edu.exam.classroom.dto.JoinClassroomRequest;
import com.edu.exam.classroom.dto.UpdateClassroomMemberRequest;
import com.edu.exam.classroom.dto.UpdateClassroomRequest;
import com.edu.exam.classroom.entity.Classroom;
import com.edu.exam.classroom.entity.ClassroomMember;
import com.edu.exam.classroom.entity.ClassroomMemberRole;
import com.edu.exam.classroom.entity.ClassroomMemberStatus;
import com.edu.exam.classroom.entity.ClassroomStatus;
import com.edu.exam.classroom.repository.ClassroomMemberRepository;
import com.edu.exam.classroom.repository.ClassroomRepository;
import com.edu.exam.classroom.service.ClassroomDeletionHook;
import com.edu.exam.classroom.service.JoinCodeGenerator;
import com.edu.exam.common.sequence.NumericIdGenerator;
import com.edu.exam.common.sequence.NumericIdSequence;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.security.UserPrincipal;
import com.edu.exam.storage.service.FileStorageService;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClassroomServiceImplTest {

    @Mock private ClassroomRepository classroomRepository;
    @Mock private ClassroomMemberRepository memberRepository;
    @Mock private UserRepository userRepository;
    @Mock private FileStorageService fileStorageService;
    @Mock private NumericIdGenerator numericIdGenerator;
    @Mock private JoinCodeGenerator joinCodeGenerator;
    @Mock private ClassroomDeletionHook deletionHook;

    private ClassroomServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ClassroomServiceImpl(
                classroomRepository,
                memberRepository,
                userRepository,
                fileStorageService,
                numericIdGenerator,
                joinCodeGenerator,
                List.of(deletionHook)
        );
    }

    @Test
    void createClassroom_assignsNumericIdJoinCodeAndOwnerMembership() {
        UserPrincipal teacher = principal(UserRole.TEACHER, "gv1");
        when(numericIdGenerator.nextId(NumericIdSequence.CLASSROOM)).thenReturn(1L);
        when(joinCodeGenerator.generateUnique(any())).thenReturn("VEDU8K3M");
        when(classroomRepository.save(any())).thenAnswer(inv -> {
            Classroom c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });
        when(memberRepository.countGroupedByClassroomIds(any(), any())).thenReturn(List.of());

        var resp = service.createClassroom(
                new CreateClassroomRequest("Toán 12A1", "12A1", "Toán", "12", "2026-2027", "Mô tả", null, true, true, 40),
                teacher
        );

        assertThat(resp.numericId()).isEqualTo(1L);
        assertThat(resp.joinCode()).isEqualTo("VEDU8K3M");
        assertThat(resp.myRole()).isEqualTo(ClassroomMemberRole.OWNER);
        ArgumentCaptor<ClassroomMember> memberCap = ArgumentCaptor.forClass(ClassroomMember.class);
        verify(memberRepository).save(memberCap.capture());
        assertThat(memberCap.getValue().getMemberRole()).isEqualTo(ClassroomMemberRole.OWNER);
        assertThat(memberCap.getValue().getStatus()).isEqualTo(ClassroomMemberStatus.ACTIVE);
    }

    @Test
    void updateClassroom_coTeacherKeepingOwnersCoverFile_skipsMediaValidation() {
        UUID classroomId = UUID.randomUUID();
        UUID coverId = UUID.randomUUID();
        UserPrincipal coTeacher = principal(UserRole.TEACHER, "gv2");
        Classroom existing = Classroom.builder()
                .numericId(2L)
                .name("Lớp cũ")
                .coverFileId(coverId)
                .status(ClassroomStatus.ACTIVE)
                .ownerId(UUID.randomUUID())
                .build();
        existing.setId(classroomId);

        when(classroomRepository.findByIdAndStatusNot(classroomId, ClassroomStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(memberRepository.findByClassroomIdAndUserIdAndStatus(classroomId, coTeacher.getId(), ClassroomMemberStatus.ACTIVE))
                .thenReturn(Optional.of(ClassroomMember.builder()
                        .classroomId(classroomId)
                        .userId(coTeacher.getId())
                        .memberRole(ClassroomMemberRole.CO_TEACHER)
                        .status(ClassroomMemberStatus.ACTIVE)
                        .build()));
        when(classroomRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(memberRepository.countGroupedByClassroomIds(any(), any())).thenReturn(List.of());
        when(fileStorageService.resolvePresignedUrls(List.of(coverId), null))
                .thenReturn(Map.of(coverId, "https://signed/cover.png"));

        var updated = service.updateClassroom(
                classroomId,
                new UpdateClassroomRequest("Lớp mới", null, "Toán", "12", "2026-2027", null, coverId, true, true, null),
                coTeacher
        );

        assertThat(updated.name()).isEqualTo("Lớp mới");
        assertThat(updated.coverResolvedUrl()).isEqualTo("https://signed/cover.png");
        verify(fileStorageService, never()).validateAccessibleMediaFiles(any(), any());
    }

    @Test
    void joinClassroom_respectsApprovalRequiredAndCapacity() {
        UUID classroomId = UUID.randomUUID();
        UserPrincipal student = principal(UserRole.STUDENT, "hs1");
        Classroom classroom = Classroom.builder()
                .numericId(3L)
                .name("Lớp Lý")
                .joinCode("PHYS2026")
                .joinCodeEnabled(true)
                .approvalRequired(false)
                .maxStudents(1)
                .status(ClassroomStatus.ACTIVE)
                .ownerId(UUID.randomUUID())
                .build();
        classroom.setId(classroomId);

        when(classroomRepository.findByJoinCodeIgnoreCaseAndStatusNot("PHYS2026", ClassroomStatus.DELETED))
                .thenReturn(Optional.of(classroom));
        when(memberRepository.existsByClassroomIdAndUserIdAndStatusIn(eq(classroomId), eq(student.getId()), any()))
                .thenReturn(false);
        when(memberRepository.countByClassroomIdAndMemberRoleAndStatus(
                classroomId, ClassroomMemberRole.STUDENT, ClassroomMemberStatus.ACTIVE
        )).thenReturn(1L);

        assertThatThrownBy(() -> service.joinClassroom(new JoinClassroomRequest("phys2026"), student))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CLASSROOM_FULL);

        // Chuyển sang cần duyệt -> cho phép tạo PENDING ngay cả khi chưa check capacity
        classroom.setApprovalRequired(true);
        when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var member = service.joinClassroom(new JoinClassroomRequest("phys2026"), student);
        assertThat(member.status()).isEqualTo(ClassroomMemberStatus.PENDING);
    }

    @Test
    void addMember_supportsIdentifierAndRejectsStudentAsCoTeacher() {
        UUID classroomId = UUID.randomUUID();
        UserPrincipal owner = principal(UserRole.TEACHER, "owner");
        User studentUser = userEntity(UserRole.STUDENT, "hs1", "hs1@vedu.vn");
        Classroom classroom = Classroom.builder()
                .numericId(4L)
                .name("Lớp Hóa")
                .status(ClassroomStatus.ACTIVE)
                .ownerId(owner.getId())
                .build();
        classroom.setId(classroomId);

        when(classroomRepository.findByIdAndStatusNot(classroomId, ClassroomStatus.DELETED))
                .thenReturn(Optional.of(classroom));
        when(memberRepository.findByClassroomIdAndUserIdAndStatus(classroomId, owner.getId(), ClassroomMemberStatus.ACTIVE))
                .thenReturn(Optional.of(ClassroomMember.builder()
                        .classroomId(classroomId)
                        .userId(owner.getId())
                        .memberRole(ClassroomMemberRole.OWNER)
                        .status(ClassroomMemberStatus.ACTIVE)
                        .build()));
        when(userRepository.findByEmailIgnoreCaseAndStatusNot("hs1@vedu.vn", UserStatus.DELETED))
                .thenReturn(Optional.of(studentUser));

        assertThatThrownBy(() -> service.addMember(
                classroomId,
                new AddClassroomMemberRequest(null, "hs1@vedu.vn", ClassroomMemberRole.CO_TEACHER),
                owner
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CLASSROOM_MEMBER_INVALID);

        when(memberRepository.existsByClassroomIdAndUserIdAndStatusIn(eq(classroomId), eq(studentUser.getId()), any()))
                .thenReturn(false);
        when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var added = service.addMember(
                classroomId,
                new AddClassroomMemberRequest(null, "hs1@vedu.vn", ClassroomMemberRole.STUDENT),
                owner
        );
        assertThat(added.userId()).isEqualTo(studentUser.getId());
        assertThat(added.status()).isEqualTo(ClassroomMemberStatus.ACTIVE);
    }

    @Test
    void deleteClassroom_invokesDeletionHooksAndBlocksWhenInUse() {
        UUID classroomId = UUID.randomUUID();
        UserPrincipal owner = principal(UserRole.TEACHER, "owner");
        Classroom classroom = Classroom.builder()
                .numericId(5L)
                .name("Lớp Sinh")
                .status(ClassroomStatus.ACTIVE)
                .ownerId(owner.getId())
                .build();
        classroom.setId(classroomId);

        when(classroomRepository.findByIdAndStatusNot(classroomId, ClassroomStatus.DELETED))
                .thenReturn(Optional.of(classroom));
        doThrow(new AppException(ErrorCode.CLASSROOM_IN_USE))
                .when(deletionHook).assertCanDeleteClassroom(classroomId);

        assertThatThrownBy(() -> service.deleteClassroom(classroomId, owner))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CLASSROOM_IN_USE);
        verify(classroomRepository, never()).save(any());
    }

    @Test
    void updateMember_approvesPendingMember() {
        UUID classroomId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UserPrincipal owner = principal(UserRole.TEACHER, "owner");
        User studentUser = userEntity(UserRole.STUDENT, "hs2", "hs2@vedu.vn");
        Classroom classroom = Classroom.builder()
                .numericId(6L)
                .name("Lớp Văn")
                .status(ClassroomStatus.ACTIVE)
                .ownerId(owner.getId())
                .build();
        classroom.setId(classroomId);

        ClassroomMember pending = ClassroomMember.builder()
                .classroomId(classroomId)
                .userId(studentUser.getId())
                .memberRole(ClassroomMemberRole.STUDENT)
                .status(ClassroomMemberStatus.PENDING)
                .build();
        pending.setId(memberId);

        when(classroomRepository.findByIdAndStatusNot(classroomId, ClassroomStatus.DELETED))
                .thenReturn(Optional.of(classroom));
        when(memberRepository.findByClassroomIdAndUserIdAndStatus(classroomId, owner.getId(), ClassroomMemberStatus.ACTIVE))
                .thenReturn(Optional.of(ClassroomMember.builder()
                        .classroomId(classroomId)
                        .userId(owner.getId())
                        .memberRole(ClassroomMemberRole.OWNER)
                        .status(ClassroomMemberStatus.ACTIVE)
                        .build()));
        when(memberRepository.findByIdAndClassroomId(memberId, classroomId))
                .thenReturn(Optional.of(pending));
        when(userRepository.findById(studentUser.getId())).thenReturn(Optional.of(studentUser));
        when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var approved = service.updateMember(
                classroomId,
                memberId,
                new UpdateClassroomMemberRequest(ClassroomMemberStatus.ACTIVE, null),
                owner
        );
        assertThat(approved.status()).isEqualTo(ClassroomMemberStatus.ACTIVE);
        assertThat(approved.joinedAt()).isNotNull();
    }

    private UserPrincipal principal(UserRole role, String username) {
        return UserPrincipal.from(userEntity(role, username, username + "@vedu.vn"));
    }

    private User userEntity(UserRole role, String username, String email) {
        User user = User.builder()
                .username(username)
                .email(email)
                .passwordHash("hash")
                .fullName("Test " + username)
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }
}
