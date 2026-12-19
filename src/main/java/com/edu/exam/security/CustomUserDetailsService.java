package com.edu.exam.security;

import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.user.entity.User;
import com.edu.exam.user.entity.UserStatus;
import com.edu.exam.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dịch vụ nạp thông tin {@link UserPrincipal} từ cơ sở dữ liệu phục vụ xác thực Spring Security.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        String normalized = identifier.trim();
        User user = userRepository.findByUsernameIgnoreCaseAndStatusNot(normalized, UserStatus.DELETED)
                .or(() -> userRepository.findByEmailIgnoreCaseAndStatusNot(normalized, UserStatus.DELETED))
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + normalized));
        return UserPrincipal.from(user);
    }

    public UserPrincipal loadUserById(UUID id) {
        User user = userRepository.findByIdAndStatusNot(id, UserStatus.DELETED)
                .orElseThrow(() -> new AppException(ErrorCode.AUTH_INVALID_TOKEN));
        return UserPrincipal.from(user);
    }
}
