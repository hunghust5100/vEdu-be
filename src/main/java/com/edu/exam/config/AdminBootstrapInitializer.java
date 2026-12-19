package com.edu.exam.config;

import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserRole;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.mapper.UserMapper;
import com.edu.exam.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tự động khởi tạo tài khoản ADMIN mặc định và các tài khoản mẫu (admin, teacher, student) khi khởi động.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final AdminBootstrapProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed-demo-users.enabled:true}")
    private boolean seedDemoUsersEnabled;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (properties.isEnabled()) {
            seedUserIfMissing(
                    properties.getUsername(),
                    properties.getEmail(),
                    properties.getPassword(),
                    properties.getFullName(),
                    UserRole.ADMIN
            );
        }

        if (seedDemoUsersEnabled) {
            seedUserIfMissing(
                    "teacher",
                    "teacher@exam.local",
                    "teacher",
                    "Demo Teacher",
                    UserRole.TEACHER
            );
            seedUserIfMissing(
                    "student",
                    "student@exam.local",
                    "student",
                    "Demo Student",
                    UserRole.STUDENT
            );
        }
    }

    private void seedUserIfMissing(
            String rawUsername,
            String rawEmail,
            String rawPassword,
            String fullName,
            UserRole role
    ) {
        String username = rawUsername.trim();
        String email = UserMapper.normalizeEmail(rawEmail);
        if (userRepository.existsByUsernameIgnoreCaseAndStatusNot(username, UserStatus.DELETED)
                || userRepository.existsByEmailIgnoreCaseAndStatusNot(email, UserStatus.DELETED)) {
            return;
        }

        User user = User.builder()
                .username(username)
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .fullName(fullName.trim())
                .role(role)
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .build();

        userRepository.save(user);
        log.info("Bootstrapped {} account with username '{}'", role, username);
    }
}
