package ua.edu.ukma.candidai.user.service;

import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.dto.request.CreateUserRequest;
import ua.edu.ukma.candidai.user.dto.request.UpdateUserRequest;
import ua.edu.ukma.candidai.user.dto.response.UserProfileSnapshot;
import ua.edu.ukma.candidai.user.dto.response.UserResponse;

import java.util.List;
import java.util.UUID;

public interface UserService {

    UserResponse createUser(CreateUserRequest request);

    UserResponse registerCandidate(String fullName, String email, String rawPassword);

    UserProfileSnapshot getProfileByEmail(String loginEmail);

    void updateNotificationEmail(String loginEmail, String notificationEmail);

    void unlinkTelegram(String loginEmail);

    UserResponse getUserById(UUID id);

    List<UserResponse> getAllUsers(UserRole role);

    UserResponse updateUser(UUID id, UpdateUserRequest request);

    void deleteUser(UUID id);
}
