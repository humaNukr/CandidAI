package ua.edu.ukma.candidai.recruitment.batch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;
import ua.edu.ukma.candidai.recruitment.model.Application;
import ua.edu.ukma.candidai.recruitment.repository.ApplicationRepository;
import ua.edu.ukma.candidai.vacancy.dto.response.VacancyResponse;
import ua.edu.ukma.candidai.vacancy.service.VacancyService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.SEED_CANDIDATE_ID;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.aValidCreateVacancyRequest;

@IntegrationTest
@Sql(scripts = "/sql/reset-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class ApplicationExportBatchJobTest {

    @TempDir
    private static Path tempExportDir;

    @Autowired
    private JobOperator jobOperator;

    @Autowired
    private Job applicationExportJob;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private VacancyService vacancyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        // Isolate generated CSV exports inside JUnit's temporary directory per test run
        registry.add("candidai.batch.export.dir", () -> tempExportDir.toString());
    }

    @BeforeEach
    void setUp() {
        VacancyResponse vacancy = vacancyService.createVacancy(aValidCreateVacancyRequest());
        UUID vacancyId = vacancy.id();

        applicationRepository.save(Application.builder()
                .id(UUID.randomUUID())
                .vacancyId(vacancyId)
                .candidateId(SEED_CANDIDATE_ID)
                .candidateName("Alice Candidate")
                .email("alice@example.com")
                .phone("+380501112233")
                .status(ApplicationStatus.APPLIED)
                .matchingScore(85)
                .appliedAt(Instant.now())
                .updatedAt(Instant.now())
                .build());
        // Seed a blank-name row to exercise the processor's IllegalArgumentException skip policy
        applicationRepository.save(Application.builder()
                .id(UUID.randomUUID())
                .vacancyId(vacancyId)
                .candidateId(null)
                .candidateName("   ")
                .email("broken@example.com")
                .phone("+380509998877")
                .status(ApplicationStatus.APPLIED)
                .appliedAt(Instant.now())
                .updatedAt(Instant.now())
                .build());
    }

    @Test
    void applicationExportJob_shouldExportValidApplicationsAndSkipInvalid() throws Exception {
        String fileName = "test-export.csv";
        JobParameters params = new JobParametersBuilder()
                .addLong("requestedAt", System.currentTimeMillis())
                .addString("outputFile", fileName)
                .addString("status", ApplicationStatus.APPLIED.name())
                .toJobParameters();

        JobExecution execution = jobOperator.start(applicationExportJob, params);

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        Path exportedFile = tempExportDir.resolve(fileName);
        assertThat(exportedFile).exists();
        List<String> lines = Files.readAllLines(exportedFile);
        assertThat(lines).hasSizeGreaterThanOrEqualTo(2);
        assertThat(lines.get(0)).contains("applicationId,vacancyId,vacancyTitle");
        assertThat(String.join("\n", lines)).contains("Alice Candidate", "a***@example.com", "Lead Cloud Architect");
        assertThat(String.join("\n", lines)).doesNotContain("broken@example.com");

        // JDBC JobRepository (spring-boot-starter-batch-jdbc) persists execution metadata in PostgreSQL,
        // so history and restart survive an application restart.
        String persistedStatus = jdbcClient
                .sql("SELECT status FROM batch_job_execution WHERE job_execution_id = :id")
                .param("id", execution.getId())
                .query(String.class)
                .single();
        assertThat(persistedStatus).isEqualTo(BatchStatus.COMPLETED.name());
    }

    @Test
    @WithMockUser(username = "admin@candidai.test", roles = "ADMIN")
    void launchApplicationExportEndpoint_shouldRunJobAndReturnExecution() throws Exception {
        mockMvc.perform(post("/api/v1/batch/jobs/application-export")
                        .param("status", "APPLIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobName").value("applicationExportJob"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.executionId").isNumber())
                .andDo(result -> {
                    String body = result.getResponse().getContentAsString();
                    String idStr = com.jayway.jsonpath.JsonPath.read(body, "$.executionId").toString();
                    mockMvc.perform(get("/api/v1/batch/jobs/executions/" + idStr))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.status").value("COMPLETED"));
                });
    }

    @Test
    @WithMockUser(username = "candidate@candidai.test", roles = "CANDIDATE")
    void launchApplicationExportEndpoint_shouldForbidCandidateRole() throws Exception {
        mockMvc.perform(post("/api/v1/batch/jobs/application-export"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@candidai.test", roles = "ADMIN")
    void getExecution_shouldReturnBadRequestForNonPositiveIdAndNotFoundForMissingId() throws Exception {
        mockMvc.perform(get("/api/v1/batch/jobs/executions/0"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/batch/jobs/executions/999999"))
                .andExpect(status().isNotFound());
    }
}
