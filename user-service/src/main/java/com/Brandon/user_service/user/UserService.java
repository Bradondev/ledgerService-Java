package com.Brandon.user_service.user;

import com.Brandon.user_service.admin.AdminUpdateUserRequest;
import com.Brandon.user_service.exception.ApiException;
import com.Brandon.user_service.user.dto.ChangePasswordRequest;
import com.Brandon.user_service.user.dto.CreateUserRequest;
import com.Brandon.user_service.user.dto.UpdateProfileRequest;
import com.Brandon.user_service.user.dto.UserResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(CreateUserRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with that email already exists");
        }
        String displayName = request.getDisplayName() == null || request.getDisplayName().isBlank()
                ? email.substring(0, email.indexOf('@'))
                : request.getDisplayName().trim();

        User user = new User(email, passwordEncoder.encode(request.getPassword()), displayName);
        return userRepository.save(user);
    }

    // Returns the user only if the email/password pair is valid and the account
    // isn't suspended. The same message is used for "no such email" and "wrong
    // password" so the endpoint can't be used to discover registered emails.
    @Transactional
    public User authenticate(String email, String password) {
        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(u -> passwordEncoder.matches(password, u.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));

        if (user.getUserStatus() == UserStatus.SUSPENDED) {
            throw ApiException.forbidden("This account has been suspended");
        }
        user.setLastLoginAt(Instant.now());
        return user;
    }

    public UserResponse getUser(UUID id) {
        return UserResponse.fromEntity(findUser(id));
    }

    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .sorted((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()))
                .map(UserResponse::fromEntity)
                .toList();
    }

    @Transactional
    public UserResponse updateProfile(UUID id, UpdateProfileRequest request) {
        User user = findUser(id);
        if (request.displayName() != null) {
            user.setDisplayName(request.displayName().trim());
        }
        if (request.baseCurrency() != null) {
            user.setBaseCurrency(request.baseCurrency());
        }
        return UserResponse.fromEntity(user);
    }

    @Transactional
    public void changePassword(UUID id, ChangePasswordRequest request) {
        User user = findUser(id);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    @Transactional
    public UserResponse adminUpdate(UUID actingAdminId, UUID targetId, AdminUpdateUserRequest request) {
        User user = findUser(targetId);
        boolean demotingSelf = actingAdminId.equals(targetId) && request.role() == UserType.NORMAL;
        boolean suspendingSelf = actingAdminId.equals(targetId) && request.status() == UserStatus.SUSPENDED;
        if (demotingSelf || suspendingSelf) {
            // Prevents an admin from locking everyone out of the admin tools.
            throw ApiException.badRequest("Admins cannot demote or suspend themselves");
        }
        if (request.role() != null) {
            user.setUserType(request.role());
        }
        if (request.status() != null) {
            user.setUserStatus(request.status());
        }
        return UserResponse.fromEntity(user);
    }

    @Transactional
    public void deleteUser(UUID id) {
        User user = findUser(id);
        if (user.getUserType() == UserType.ADMIN && userRepository.countByUserType(UserType.ADMIN) == 1) {
            throw ApiException.badRequest("Cannot delete the last admin");
        }
        userRepository.delete(user);
    }

    private User findUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found: " + id));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
