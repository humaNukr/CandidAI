package ua.edu.ukma.candidai.user.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.model.User;
import ua.edu.ukma.candidai.user.repository.UserRepository;

import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(BootstrapAdminProperties.class)
public class AdminBootstrapInitializer implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CommonGenerator commonGenerator;
    private final BootstrapAdminProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = properties.email();
        String password = properties.password();
        // Skip silently when bootstrap credentials are omitted (e.g. after initial setup or in tests)
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Bootstrap admin password must be at least 8 characters long");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        // Ignore passwordless SQL seed placeholders so bootstrap still provisions a login-capable admin
        if (userRepository.existsByRoleAndPasswordHashIsNotNull(UserRole.ADMIN)
                || userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }

        User admin = User.builder()
                .id(commonGenerator.uuid())
                .fullName(properties.fullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(password))
                .role(UserRole.ADMIN)
                .createdAt(commonGenerator.now())
                .build();

        userRepository.save(admin);
        log.info("Provisioned initial admin account: {}", normalizedEmail);
    }
}
