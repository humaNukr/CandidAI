package ua.edu.ukma.candidai.user.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import ua.edu.ukma.candidai.user.UserRole;

import java.util.List;

/**
 * Demo accounts provisioned on startup. Credentials come from configuration / environment
 * variables (see {@code candidai.security.seed-data.accounts}) and are never hardcoded in code.
 */
@ConfigurationProperties(prefix = "candidai.security.seed-data")
public record SeedDataProperties(List<Account> accounts) {

    public SeedDataProperties {
        accounts = accounts == null ? List.of() : List.copyOf(accounts);
    }

    public record Account(String email, String fullName, String password, UserRole role) {
    }
}
