package ua.edu.ukma.candidai.user.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "candidai.security.bootstrap-admin")
public record BootstrapAdminProperties(
        String email,
        String password,
        String fullName
) {

    public BootstrapAdminProperties {
        if (fullName == null || fullName.isBlank()) {
            fullName = "System Administrator";
        }
    }
}
