package ua.edu.ukma.candidai.recruitment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ua.edu.ukma.candidai.recruitment.ApplicationDetails;
import ua.edu.ukma.candidai.recruitment.RecruitmentApi;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.dto.request.UpdateApplicationStatusRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.ApplicationResponse;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RecruitmentApiImpl implements RecruitmentApi {

    private final ApplicationService applicationService;

    @Override
    public ApplicationDetails getApplication(UUID applicationId) {
        return toDetails(applicationService.getById(applicationId));
    }

    @Override
    public List<ApplicationDetails> getApplicationsByCandidateId(UUID candidateId) {
        return applicationService.getApplicationsByCandidate(candidateId).stream()
                .map(this::toDetails)
                .toList();
    }

    private ApplicationDetails toDetails(ApplicationResponse app) {
        return new ApplicationDetails(
                app.id(),
                app.vacancyId(),
                app.candidateName(),
                app.email(),
                app.phone(),
                app.resumeUrl(),
                app.status(),
                app.matchingScore(),
                app.comment()
        );
    }

    @Override
    public void updateStatus(UUID applicationId, ApplicationStatus status, String comment) {
        updateStatus(applicationId, status, null, comment);
    }

    @Override
    public void updateStatus(UUID applicationId, ApplicationStatus status, Integer matchingScore, String comment) {
        applicationService.updateStatus(
                applicationId,
                new UpdateApplicationStatusRequest(status, comment, matchingScore)
        );
    }
}
