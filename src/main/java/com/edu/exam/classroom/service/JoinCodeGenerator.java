package com.edu.exam.classroom.service;

import java.security.SecureRandom;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * Sinh mã tham gia lớp học ngẫu nhiên 8 ký tự in hoa dễ đọc (bỏ qua I, O, 0, 1 để tránh nhầm lẫn).
 */
@Component
public class JoinCodeGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final int MAX_ATTEMPTS = 10;

    private final SecureRandom random = new SecureRandom();

    public String generateUnique(Predicate<String> existsChecker) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = generateRaw();
            if (!existsChecker.test(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique classroom join code after " + MAX_ATTEMPTS + " attempts");
    }

    public String generateRaw() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
