package com.Brandon.user_service.config;

import com.Brandon.user_service.user.User;
import com.Brandon.user_service.user.UserRepository;
import com.Brandon.user_service.user.UserStatus;
import com.Brandon.user_service.user.UserType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

// Registration always creates NORMAL users, so the very first admin has to
// come from somewhere: set ADMIN_EMAIL / ADMIN_PASSWORD and on every startup this
// makes that account an active ADMIN whose password is ADMIN_PASSWORD, creating it
// if needed. The environment is the source of truth, so it doubles as recovery for a
// forgotten or changed admin password.
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.bootstrap-admin.email:}") String email,
                          @Value("${app.bootstrap-admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            log.warn("ADMIN_EMAIL / ADMIN_PASSWORD not set: no admin account was created or updated");
            return;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        var existing = userRepository.findByEmailIgnoreCase(normalized);
        if (existing.isEmpty()) {
            userRepository.save(promote(new User(normalized, passwordEncoder.encode(password), "Admin")));
            log.info("Created admin account {}", normalized);
            return;
        }

        User admin = existing.get();
        if (admin.getUserType() != UserType.ADMIN) {
            log.info("Promoted {} to ADMIN", normalized);
        }
        promote(admin);
        // An account registered earlier (or an older ADMIN_PASSWORD) would otherwise keep its old password.
        if (!passwordEncoder.matches(password, admin.getPasswordHash())) {
            admin.setPasswordHash(passwordEncoder.encode(password));
            log.info("Set {}'s password from ADMIN_PASSWORD", normalized);
        }
        if (admin.getUserStatus() == UserStatus.SUSPENDED) {
            admin.setUserStatus(UserStatus.VERIFIED);
            log.info("Reactivated suspended admin {}", normalized);
        }
    }

    private static User promote(User user) {
        user.setUserType(UserType.ADMIN);
        return user;
    }
}
