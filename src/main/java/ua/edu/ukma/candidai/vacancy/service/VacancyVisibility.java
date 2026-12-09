package ua.edu.ukma.candidai.vacancy.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.vacancy.dto.response.VacancyResponse;
import ua.edu.ukma.candidai.vacancy.model.VacancyStatus;

import java.util.UUID;

public final class VacancyVisibility {

    private static final String ROLE_RECRUITER = "ROLE_RECRUITER";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    private VacancyVisibility() {
    }

    public static boolean canManageVacancies(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String role = authority.getAuthority();
            if (ROLE_RECRUITER.equals(role) || ROLE_ADMIN.equals(role)) {
                return true;
            }
        }
        return false;
    }

    public static VacancyStatus effectiveFilterStatus(
            VacancyStatus requestedStatus,
            Authentication authentication
    ) {
        // Non-staff callers can only browse OPEN vacancies regardless of requested status filters.
        return canManageVacancies(authentication) ? requestedStatus : VacancyStatus.OPEN;
    }

    public static VacancyResponse requireVisibleVacancy(
            VacancyResponse vacancy,
            UUID requestedId,
            Authentication authentication
    ) {
        // Hide DRAFT/CLOSED vacancies behind 404 for public and candidate callers.
        if (vacancy.status() != VacancyStatus.OPEN && !canManageVacancies(authentication)) {
            throw new ResourceNotFoundException("Vacancy not found with id: " + requestedId);
        }
        return vacancy;
    }
}
