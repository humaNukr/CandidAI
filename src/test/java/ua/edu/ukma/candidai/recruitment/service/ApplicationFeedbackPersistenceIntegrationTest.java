package ua.edu.ukma.candidai.recruitment.service;

import com.github.database.rider.core.api.configuration.DBUnit;
import com.github.database.rider.core.api.dataset.DataSet;
import com.github.database.rider.core.api.dataset.ExpectedDataSet;
import com.github.database.rider.spring.api.DBRider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.recruitment.dto.request.SubmitInterviewFeedbackRequest;
import ua.edu.ukma.candidai.recruitment.dto.response.InterviewFeedbackResponse;

import static org.assertj.core.api.Assertions.*;
import static ua.edu.ukma.candidai.recruitment.RecruitmentTestResources.*;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.*;

// Disable DBUnit connection caching so dataset setup/verification aligns with Spring's datasource
@IntegrationTest
@DBRider
@DBUnit(caseSensitiveTableNames = true, cacheConnection = false)
class ApplicationFeedbackPersistenceIntegrationTest {

    @Autowired
    private ApplicationService applicationService;

    @Test
    @DisplayName("submitFeedback with interviewerId should persist feedback and interviewerId in PostgreSQL")
    @DataSet(value = "datasets/recruitment/application-in-interview.yml")
    // Ignore generated UUID and timestamp while asserting all persisted columns including interviewer_id
    @ExpectedDataSet(
            value = "datasets/recruitment/expected-after-submit-feedback.yml",
            ignoreCols = {"id", "created_at"}
    )
    void givenInterviewerId_submitFeedback_shouldPersistInterviewerIdInPostgres() {
        SubmitInterviewFeedbackRequest request = validSubmitFeedbackRequest();
        InterviewFeedbackResponse expected = aFeedbackResponse();

        InterviewFeedbackResponse actual = applicationService.submitFeedback(
                DEFAULT_APPLICATION_ID,
                request,
                SEED_RECRUITER_ID
        );

        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFields("id", "createdAt")
                .isEqualTo(expected);
    }
}
