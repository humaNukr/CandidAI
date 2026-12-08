package ua.edu.ukma.candidai.recruitment;

import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

import java.util.List;
import java.util.UUID;

public interface RecruitmentApi {

    ApplicationDetails getApplication(UUID applicationId);

    List<ApplicationDetails> getApplicationsByCandidateId(UUID candidateId);

    void updateStatus(UUID applicationId, ApplicationStatus status, String comment);

    void updateStatus(UUID applicationId, ApplicationStatus status, Integer matchingScore, String comment);
}
