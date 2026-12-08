package ua.edu.ukma.candidai.user.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class PasswordEncoderConfig {

    private static final int SALT_LENGTH_BYTES = 16;
    private static final int HASH_LENGTH_BYTES = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KILOBYTES = 16384;
    private static final int ITERATIONS = 3;

    @Bean
    public PasswordEncoder passwordEncoder() {
        // OWASP-aligned Argon2id configuration (16 MiB memory, 3 iterations) for brute-force resistance.
        Argon2PasswordEncoder argon2PasswordEncoder = new Argon2PasswordEncoder(
                SALT_LENGTH_BYTES,
                HASH_LENGTH_BYTES,
                PARALLELISM,
                MEMORY_KILOBYTES,
                ITERATIONS
        );

        Map<String, PasswordEncoder> encoders = new HashMap<>();
        encoders.put("argon2", argon2PasswordEncoder);

        // DelegatingPasswordEncoder prefixes hashes with "{argon2}" so future algorithm upgrades remain non-breaking.
        DelegatingPasswordEncoder delegatingPasswordEncoder = new DelegatingPasswordEncoder("argon2", encoders);
        // Fallback matcher handles unprefixed Argon2 hashes if any exist without an algorithm ID prefix.
        delegatingPasswordEncoder.setDefaultPasswordEncoderForMatches(argon2PasswordEncoder);

        return delegatingPasswordEncoder;
    }
}
