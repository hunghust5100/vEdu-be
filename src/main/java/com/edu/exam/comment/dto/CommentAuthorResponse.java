package com.edu.exam.comment.dto;

import com.edu.exam.user.entity.UserRole;
import java.util.UUID;

/**
 * Thông tin người gửi bình luận kèm vai trò hiển thị badge Học sinh / Giáo viên / Admin.
 */
public record CommentAuthorResponse(
        UUID id,
        String fullName,
        String avatarUrl,
        UserRole role
) {
}
