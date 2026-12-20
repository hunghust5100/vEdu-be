package com.edu.exam.security.rbac;

import com.edu.exam.user.entity.UserRole;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Ánh xạ tĩnh từ vai trò {@link UserRole} sang tập quyền {@link Permission} và {@link GrantedAuthority}.
 */
public final class RolePermissionMapping {

    private static final Map<UserRole, Set<Permission>> ROLE_PERMISSIONS = buildMapping();

    private RolePermissionMapping() {
    }

    private static Map<UserRole, Set<Permission>> buildMapping() {
        EnumMap<UserRole, Set<Permission>> map = new EnumMap<>(UserRole.class);
        map.put(UserRole.ADMIN, Collections.unmodifiableSet(EnumSet.allOf(Permission.class)));
        map.put(
                UserRole.TEACHER,
                Collections.unmodifiableSet(EnumSet.of(
                        Permission.EXAM_READ,
                        Permission.EXAM_CREATE,
                        Permission.EXAM_UPDATE,
                        Permission.EXAM_DELETE,
                        Permission.EXAM_PUBLISH,
                        Permission.QUESTION_READ,
                        Permission.QUESTION_CREATE,
                        Permission.QUESTION_UPDATE,
                        Permission.QUESTION_DELETE,
                        Permission.TOPIC_READ,
                        Permission.QUESTION_COMMENT_READ,
                        Permission.QUESTION_COMMENT_CREATE,
                        Permission.QUESTION_COMMENT_MODERATE,
                        Permission.OCR_RUN,
                        Permission.FILE_UPLOAD,
                        Permission.FILE_READ,
                        Permission.FILE_DELETE,
                        Permission.CLASSROOM_READ,
                        Permission.CLASSROOM_CREATE,
                        Permission.CLASSROOM_UPDATE,
                        Permission.CLASSROOM_DELETE,
                        Permission.CLASSROOM_MANAGE_MEMBERS,
                        Permission.COURSE_READ,
                        Permission.COURSE_CREATE,
                        Permission.COURSE_UPDATE,
                        Permission.COURSE_DELETE,
                        Permission.EXAM_SESSION_READ,
                        Permission.EXAM_SESSION_CREATE,
                        Permission.EXAM_SESSION_UPDATE,
                        Permission.EXAM_SESSION_DELETE,
                        Permission.EXAM_SESSION_MANAGE,
                        Permission.ATTEMPT_TAKE,
                        Permission.ATTEMPT_READ_OWN,
                        Permission.ATTEMPT_READ_ALL,
                        Permission.GRADING_GRADE,
                        Permission.GRADING_PUBLISH,
                        Permission.ANALYTICS_READ
                ))
        );
        map.put(
                UserRole.STUDENT,
                Collections.unmodifiableSet(EnumSet.of(
                        Permission.EXAM_READ,
                        Permission.TOPIC_READ,
                        Permission.QUESTION_COMMENT_READ,
                        Permission.QUESTION_COMMENT_CREATE,
                        Permission.FILE_UPLOAD,
                        Permission.FILE_READ,
                        Permission.FILE_DELETE,
                        Permission.CLASSROOM_READ,
                        Permission.COURSE_READ,
                        Permission.EXAM_SESSION_READ,
                        Permission.ATTEMPT_TAKE,
                        Permission.ATTEMPT_READ_OWN
                ))
        );
        return Collections.unmodifiableMap(map);
    }

    public static Set<Permission> getPermissions(UserRole role) {
        return ROLE_PERMISSIONS.getOrDefault(role, Set.of());
    }

    public static List<GrantedAuthority> getAuthorities(UserRole role) {
        Set<Permission> permissions = getPermissions(role);
        List<GrantedAuthority> authorities = new ArrayList<>(permissions.size() + 1);
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
        for (Permission permission : permissions) {
            authorities.add(new SimpleGrantedAuthority(permission.name()));
        }
        return Collections.unmodifiableList(authorities);
    }
}
