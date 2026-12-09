package ua.edu.ukma.candidai.user.security;

import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.model.User;

import java.time.Instant;
import java.util.UUID;

public final class UserSecurityTestResources {

    public static final String RAW_PASSWORD = "SecretPassword123!";
    public static final String WRONG_PASSWORD = "WrongPassword999!";
    public static final String TEST_EMAIL = "recruiter@candidai.com";
    public static final String MISSING_EMAIL = "missing@candidai.com";
    public static final String BOOTSTRAP_ADMIN_EMAIL = "Admin@Example.com";
    public static final String BOOTSTRAP_ADMIN_NORMALIZED_EMAIL = "admin@example.com";
    public static final String BOOTSTRAP_ADMIN_NAME = "Platform Admin";
    public static final String BOOTSTRAP_ADMIN_PASSWORD = "StrongAdminPassword123!";
    public static final String ENCODED_ADMIN_PASSWORD = "{argon2}$argon2id$bootstrapped";
    public static final UUID BOOTSTRAP_ADMIN_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    public static final Instant BOOTSTRAP_CREATED_AT = Instant.parse("2026-10-12T12:00:00Z");

    private UserSecurityTestResources() {
    }

    public static User testUser(String encodedPassword) {
        return User.builder()
                .id(UUID.fromString("11111111-1111-1111-1111-111111111111"))
                .fullName("Recruiter User")
                .email(TEST_EMAIL)
                .passwordHash(encodedPassword)
                .role(UserRole.RECRUITER)
                .createdAt(Instant.parse("2026-10-12T12:00:00Z"))
                .build();
    }

    public static User expectedBootstrappedAdmin() {
        return User.builder()
                .id(BOOTSTRAP_ADMIN_ID)
                .fullName(BOOTSTRAP_ADMIN_NAME)
                .email(BOOTSTRAP_ADMIN_NORMALIZED_EMAIL)
                .passwordHash(ENCODED_ADMIN_PASSWORD)
                .role(UserRole.ADMIN)
                .createdAt(BOOTSTRAP_CREATED_AT)
                .build();
    }
}
