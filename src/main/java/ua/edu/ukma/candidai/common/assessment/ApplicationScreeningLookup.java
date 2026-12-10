package ua.edu.ukma.candidai.common.assessment;

import java.util.Optional;
import java.util.UUID;

public interface ApplicationScreeningLookup {

    Optional<ScreeningReportView> findLatestScreening(UUID applicationId);
}
