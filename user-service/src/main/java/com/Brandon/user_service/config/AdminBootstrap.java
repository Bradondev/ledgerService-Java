package com.Brandon.user_service.config;

import com.Brandon.user_service.user.User;
import com.Brandon.user_service.user.UserRepository;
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
// come from somewhere: set ADMIN_EMAIL / ADMIN_PASSWORD and this creates that
// user (or promotes them if they already registered) on startup.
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
            return;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        User admin = userRepository.findByEmailIgnoreCase(normalized)
                .orElseGet(() -> userRepository.save(
                        new User(normalized, passwordEncoder.encode(password), "Admin")));
        if (admin.getUserType() != UserType.ADMIN) {
            admin.setUserType(UserType.ADMIN);
            log.info("Promoted {} to ADMIN", normalized);
        }
    }
}
