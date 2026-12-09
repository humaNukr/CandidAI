package ua.edu.ukma.candidai.user.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.user.model.User;
import ua.edu.ukma.candidai.user.repository.UserRepository;

import java.util.Locale;

@Slf4j
@Component
// Restrict hardcoded demo accounts strictly to non-prod profiles
@Profile("!prod")
@RequiredArgsConstructor
@EnableConfigurationProperties(SeedDataProperties.class)
@ConditionalOnProperty(name = "candidai.security.seed-data.enabled", havingValue = "true", matchIfMissing = true)
public class SecurityDataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CommonGenerator commonGenerator;
    private final SeedDataProperties seedDataProperties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (SeedDataProperties.Account account : seedDataProperties.accounts()) {
            if (account.password() == null || account.password().isBlank()) {
                log.warn("Skipping seed account {}: no password configured", account.email());
                continue;
            }
            // Check per account so seeding stays idempotent across restarts and preserves existing users.
            if (!userRepository.existsByEmailIgnoreCase(account.email())) {
                User user = User.builder()
                        .id(commonGenerator.uuid())
                        .fullName(account.fullName())
                        .email(account.email().toLowerCase(Locale.ROOT))
                        .passwordHash(passwordEncoder.encode(account.password()))
                        .role(account.role())
                        .createdAt(commonGenerator.now())
                        .build();

                userRepository.save(user);
                log.info("Provisioned default user: {} with role ROLE_{}", account.email(), account.role());
            }
        }
    }
}
