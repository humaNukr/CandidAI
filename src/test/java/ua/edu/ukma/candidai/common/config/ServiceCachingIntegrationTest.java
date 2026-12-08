package ua.edu.ukma.candidai.common.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.jdbc.Sql;
import ua.edu.ukma.candidai.common.annotation.IntegrationTest;
import ua.edu.ukma.candidai.company.dto.request.CreateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.request.UpdateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.response.CompanyResponse;
import ua.edu.ukma.candidai.company.service.CompanyService;
import ua.edu.ukma.candidai.vacancy.dto.request.CreateVacancyRequest;
import ua.edu.ukma.candidai.vacancy.dto.request.UpdateVacancyStatusRequest;
import ua.edu.ukma.candidai.vacancy.dto.response.VacancyResponse;
import ua.edu.ukma.candidai.vacancy.model.VacancyStatus;
import ua.edu.ukma.candidai.vacancy.service.VacancyService;

import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.edu.ukma.candidai.testutils.IntegrationTestResources.aValidCreateVacancyRequest;

@IntegrationTest
@Sql(scripts = "/sql/reset-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class ServiceCachingIntegrationTest {

    @Autowired
    private VacancyService vacancyService;

    @Autowired
    private CompanyService companyService;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name -> {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        });
    }

    @Test
    void vacancyService_shouldCacheOnGetAndEvictOnStatusUpdate() {
        CreateVacancyRequest createRequest = aValidCreateVacancyRequest();
        VacancyResponse created = vacancyService.createVacancy(createRequest);

        // Creation does not pre-warm vacanciesById; only reads populate it and mutations evict it.
        Cache cache = Objects.requireNonNull(cacheManager.getCache(CacheConfig.VACANCIES_BY_ID_CACHE));
        assertThat(cache.get(created.id())).isNull();

        VacancyResponse fetched = vacancyService.getVacancyById(created.id());
        assertThat(fetched.id()).isEqualTo(created.id());
        assertThat(cache.get(created.id())).isNotNull();

        vacancyService.updateVacancyStatus(created.id(), new UpdateVacancyStatusRequest(VacancyStatus.PAUSED));
        assertThat(cache.get(created.id())).isNull();
    }

    @Test
    void companyService_shouldCacheAndEvictOnUpdate() {
        CompanyResponse created = companyService.createCompany(new CreateCompanyRequest(
                "CacheTech LLC",
                "Tech company for cache test",
                "https://cachetech.example.com/logo.png",
                "hr@cachetech.example.com"
        ));

        Cache byIdCache = Objects.requireNonNull(cacheManager.getCache(CacheConfig.COMPANIES_BY_ID_CACHE));
        Cache listCache = Objects.requireNonNull(cacheManager.getCache(CacheConfig.COMPANIES_LIST_CACHE));

        companyService.getCompanyById(created.id());
        companyService.getCompanies(null);
        assertThat(byIdCache.get(created.id())).isNotNull();
        // Unfiltered getCompanies(null) stores its cached list under the synthetic "ALL" key.
        assertThat(listCache.get("ALL")).isNotNull();

        companyService.updateCompany(created.id(), new UpdateCompanyRequest(
                "CacheTech Updated",
                "Updated description",
                "https://cachetech.example.com/logo-new.png",
                "careers@cachetech.example.com"
        ));
        assertThat(byIdCache.get(created.id())).isNull();
        assertThat(listCache.get("ALL")).isNull();
    }

    // Vacancy changes must evict companiesById because CompanyResponse embeds vacancy-derived details.
    @Test
    void vacancyMutations_shouldEvictCompanyByIdCache() {
        VacancyResponse created = vacancyService.createVacancy(aValidCreateVacancyRequest());
        var companyId = created.companyId();
        Cache companyByIdCache = Objects.requireNonNull(cacheManager.getCache(CacheConfig.COMPANIES_BY_ID_CACHE));

        companyService.getCompanyById(companyId);
        assertThat(companyByIdCache.get(companyId)).isNotNull();

        vacancyService.updateVacancyStatus(created.id(), new UpdateVacancyStatusRequest(VacancyStatus.PAUSED));
        assertThat(companyByIdCache.get(companyId)).isNull();

        companyService.getCompanyById(companyId);
        assertThat(companyByIdCache.get(companyId)).isNotNull();

        vacancyService.deleteVacancy(created.id());
        assertThat(companyByIdCache.get(companyId)).isNull();
    }
}
