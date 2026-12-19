package com.edu.exam.user.repository;

import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository thao tác dữ liệu bảng users, hỗ trợ truy vấn động bằng Specification.
 */
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByIdAndStatusNot(UUID id, UserStatus excludedStatus);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByEmailIgnoreCaseAndStatusNot(String email, UserStatus excludedStatus);

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByUsernameIgnoreCaseAndStatusNot(String username, UserStatus excludedStatus);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndStatusNot(String email, UserStatus excludedStatus);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCaseAndStatusNot(String username, UserStatus excludedStatus);

    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByPhoneNumberAndStatusNot(String phoneNumber, UserStatus excludedStatus);

    boolean existsByPhoneNumberAndIdNot(String phoneNumber, UUID id);

    boolean existsByPhoneNumberAndIdNotAndStatusNot(String phoneNumber, UUID id, UserStatus excludedStatus);

    boolean existsByRole(UserRole role);
}
