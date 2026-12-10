package ua.edu.ukma.candidai.user.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.audit.annotation.AuditAction;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.dto.request.CreateUserRequest;
import ua.edu.ukma.candidai.user.dto.request.UpdateUserRequest;
import ua.edu.ukma.candidai.user.dto.response.UserProfileSnapshot;
import ua.edu.ukma.candidai.user.dto.response.UserResponse;
import ua.edu.ukma.candidai.user.model.User;
import ua.edu.ukma.candidai.user.repository.UserRepository;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final CommonGenerator commonGenerator;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    @AuditAction(action = "CREATE_USER", description = "Register or create user")
    public UserResponse createUser(CreateUserRequest request) {
        return persistUser(
                request.fullName(),
                request.email(),
                request.password(),
                request.role(),
                request.telegramChatId()
        );
    }

    @Override
    @Transactional
    @AuditAction(action = "REGISTER_CANDIDATE", description = "Self-register candidate account")
    public UserResponse registerCandidate(String fullName, String email, String rawPassword) {
        // Hardcode CANDIDATE role on self-registration so callers cannot elevate privileges.
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return persistUser(fullName.trim(), normalizedEmail, rawPassword, UserRole.CANDIDATE, null);
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileSnapshot getProfileByEmail(String loginEmail) {
        return userMapper.toProfileSnapshot(findUserByEmailOrThrow(loginEmail));
    }

    @Override
    @Transactional
    @AuditAction(action = "UPDATE_NOTIFICATION_EMAIL", description = "Update user notification email")
    public void updateNotificationEmail(String loginEmail, String notificationEmail) {
        User user = findUserByEmailOrThrow(loginEmail);
        String normalized = notificationEmail == null || notificationEmail.isBlank()
                ? null
                : notificationEmail.trim();
        user.setNotificationEmail(normalized);
        userRepository.save(user);
    }

    @Override
    @Transactional
    @AuditAction(action = "UNLINK_TELEGRAM", description = "Unlink Telegram chat from user profile")
    public void unlinkTelegram(String loginEmail) {
        User user = findUserByEmailOrThrow(loginEmail);
        user.setTelegramChatId(null);
        userRepository.save(user);
    }

    private UserResponse persistUser(
            String fullName,
            String email,
            String rawPassword,
            UserRole role,
            String telegramChatId) {
        // Enforce case-insensitive email uniqueness before encoding and persisting.
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("User with email " + email + " already exists");
        }

        User user = User.builder()
                .id(commonGenerator.uuid())
                .fullName(fullName)
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .telegramChatId(telegramChatId)
                .createdAt(commonGenerator.now())
                .build();

        User saved = userRepository.save(user);
        return userMapper.toResponse(saved);
    }

    private User findUserByEmailOrThrow(String loginEmail) {
        return userRepository.findByEmailIgnoreCase(loginEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + loginEmail));
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(UUID id) {
        User user = findUserOrThrow(id);

        return userMapper.toResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers(UserRole role) {
        List<User> users = role != null
                ? userRepository.findByRole(role)
                : userRepository.findAll();

        return users.stream()
                .map(userMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public UserResponse updateUser(UUID id, UpdateUserRequest request) {
        User user = findUserOrThrow(id);

        userMapper.updateUserFromRequest(request, user);

        User updated = userRepository.save(user);
        return userMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteUser(UUID id) {
        // Load first so nonexistent IDs surface as 404 ResourceNotFoundException rather than a silent no-op.
        User user = findUserOrThrow(id);

        userRepository.deleteById(user.getId());
    }

    private User findUserOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }
}
