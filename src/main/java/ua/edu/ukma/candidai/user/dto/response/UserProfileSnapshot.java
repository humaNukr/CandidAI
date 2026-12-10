package ua.edu.ukma.candidai.user.dto.response;

import java.util.UUID;

/**
 * Web-layer view of the authenticated user's profile and notification settings.
 */
public record UserProfileSnapshot(
        UUID userId,
        String fullName,
        String loginEmail,
        String notificationEmail,
        String effectiveNotificationEmail,
        String telegramChatId
) {}
