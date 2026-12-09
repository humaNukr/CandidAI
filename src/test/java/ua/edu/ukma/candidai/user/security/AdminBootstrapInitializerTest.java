package ua.edu.ukma.candidai.user.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.model.User;
import ua.edu.ukma.candidai.user.repository.UserRepository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ua.edu.ukma.candidai.user.security.UserSecurityTestResources.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapInitializerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private CommonGenerator commonGenerator;

    @Test
    void givenValidBootstrapCredentialsAndNoAdmin_run_shouldProvisionEncodedAdmin() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties(
                " " + BOOTSTRAP_ADMIN_EMAIL + " ",
                BOOTSTRAP_ADMIN_PASSWORD,
                " " + BOOTSTRAP_ADMIN_NAME + " "
        );
        AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
                userRepository, passwordEncoder, commonGenerator, properties
        );
        User expected = expectedBootstrappedAdmin();

        when(userRepository.existsByRoleAndPasswordHashIsNotNull(UserRole.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase(BOOTSTRAP_ADMIN_NORMALIZED_EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(BOOTSTRAP_ADMIN_PASSWORD)).thenReturn(ENCODED_ADMIN_PASSWORD);
        when(commonGenerator.uuid()).thenReturn(BOOTSTRAP_ADMIN_ID);
        when(commonGenerator.now()).thenReturn(BOOTSTRAP_CREATED_AT);

        initializer.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue())
                .usingRecursiveComparison()
                .isEqualTo(expected);
    }

    @Test
    void givenBlankBootstrapCredentials_run_shouldSkipProvisioning() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties("", "   ", null);
        AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
                userRepository, passwordEncoder, commonGenerator, properties
        );

        initializer.run(new DefaultApplicationArguments());

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void givenShortBootstrapPassword_run_shouldThrowIllegalStateException() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties(
                BOOTSTRAP_ADMIN_EMAIL,
                "short",
                BOOTSTRAP_ADMIN_NAME
        );
        AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
                userRepository, passwordEncoder, commonGenerator, properties
        );

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 8 characters");
        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void givenExistingLoginCapableAdmin_run_shouldSkipProvisioning() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties(
                BOOTSTRAP_ADMIN_EMAIL,
                BOOTSTRAP_ADMIN_PASSWORD,
                null
        );
        AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
                userRepository, passwordEncoder, commonGenerator, properties
        );

        when(userRepository.existsByRoleAndPasswordHashIsNotNull(UserRole.ADMIN)).thenReturn(true);

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void givenExistingEmail_run_shouldSkipProvisioning() {
        BootstrapAdminProperties properties = new BootstrapAdminProperties(
                BOOTSTRAP_ADMIN_EMAIL,
                BOOTSTRAP_ADMIN_PASSWORD,
                null
        );
        AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
                userRepository, passwordEncoder, commonGenerator, properties
        );

        when(userRepository.existsByRoleAndPasswordHashIsNotNull(UserRole.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase(BOOTSTRAP_ADMIN_NORMALIZED_EMAIL)).thenReturn(true);

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }
}
