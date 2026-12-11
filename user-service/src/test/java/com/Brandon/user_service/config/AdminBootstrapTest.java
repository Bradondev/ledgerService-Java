package com.Brandon.user_service.config;

import com.Brandon.user_service.user.User;
import com.Brandon.user_service.user.UserRepository;
import com.Brandon.user_service.user.UserStatus;
import com.Brandon.user_service.user.UserType;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(repository, encoder, email, password);
    }

    @Test
    void createsAdminWhenNoAccountExists() {
        when(repository.findByEmailIgnoreCase("admin@test.dev")).thenReturn(Optional.empty());
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        bootstrap(" Admin@Test.dev ", "AdminPass123!").run(null);

        verify(repository).save(org.mockito.ArgumentMatchers.argThat(u ->
                u.getEmail().equals("admin@test.dev")
                        && u.getUserType() == UserType.ADMIN
                        && encoder.matches("AdminPass123!", u.getPasswordHash())));
    }

    @Test
    void existingAccountIsPromotedAndGetsTheConfiguredPassword() {
        // e.g. the person registered through the app first, with a different password
        User registered = new User("admin@test.dev", encoder.encode("SomethingElse1!"), "Me");
        when(repository.findByEmailIgnoreCase("admin@test.dev")).thenReturn(Optional.of(registered));

        bootstrap("admin@test.dev", "AdminPass123!").run(null);

        assertThat(registered.getUserType()).isEqualTo(UserType.ADMIN);
        assertThat(encoder.matches("AdminPass123!", registered.getPasswordHash())).isTrue();
        verify(repository, never()).save(any());
    }

    @Test
    void suspendedAdminIsReactivated() {
        User admin = new User("admin@test.dev", encoder.encode("AdminPass123!"), "Admin");
        admin.setUserType(UserType.ADMIN);
        admin.setUserStatus(UserStatus.SUSPENDED);
        when(repository.findByEmailIgnoreCase("admin@test.dev")).thenReturn(Optional.of(admin));

        bootstrap("admin@test.dev", "AdminPass123!").run(null);

        assertThat(admin.getUserStatus()).isEqualTo(UserStatus.VERIFIED);
    }

    @Test
    void matchingPasswordIsLeftAlone() {
        String hash = encoder.encode("AdminPass123!");
        User admin = new User("admin@test.dev", hash, "Admin");
        admin.setUserType(UserType.ADMIN);
        when(repository.findByEmailIgnoreCase("admin@test.dev")).thenReturn(Optional.of(admin));

        bootstrap("admin@test.dev", "AdminPass123!").run(null);

        assertThat(admin.getPasswordHash()).isEqualTo(hash);
    }

    @Test
    void doesNothingWhenNotConfigured() {
        bootstrap("", "").run(null);
        bootstrap("admin@test.dev", " ").run(null);

        verify(repository, never()).findByEmailIgnoreCase(any());
    }
}
