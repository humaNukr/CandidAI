package ua.edu.ukma.candidai.company.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.edu.ukma.candidai.common.config.CacheConfig;
import ua.edu.ukma.candidai.common.exception.DuplicateResourceException;
import ua.edu.ukma.candidai.common.exception.ResourceNotFoundException;
import ua.edu.ukma.candidai.common.util.CommonGenerator;
import ua.edu.ukma.candidai.company.dto.request.CreateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.request.UpdateCompanyRequest;
import ua.edu.ukma.candidai.company.dto.response.CompanyResponse;
import ua.edu.ukma.candidai.company.dto.response.CompanySummaryResponse;
import ua.edu.ukma.candidai.company.model.Company;
import ua.edu.ukma.candidai.company.repository.CompanyRepository;
import ua.edu.ukma.candidai.vacancy.VacancyApi;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;
    private final CompanyMapper companyMapper;
    private final CommonGenerator commonGenerator;
    private final VacancyApi vacancyApi;

    @Override
    // Evict all list cache entries because the new company may match any cached name filter.
    @CacheEvict(value = CacheConfig.COMPANIES_LIST_CACHE, allEntries = true)
    public CompanyResponse createCompany(CreateCompanyRequest request) {
        if (companyRepository.existsByNameIgnoreCase(request.name())) {
            throw new DuplicateResourceException("Company with name '" + request.name() + "' already exists");
        }

        Company company = companyMapper.toEntity(request);
        company.setId(commonGenerator.uuid());
        company.setCreatedAt(commonGenerator.now());

        Company saved = companyRepository.save(company);
        // Newly created companies start with zero active vacancies, skipping an extra count query.
        return companyMapper.toResponse(saved, 0);
    }

    @Override
    @Transactional(readOnly = true)
    // Cache full details including activeVacanciesCount; evicted by company and vacancy writes.
    @Cacheable(value = CacheConfig.COMPANIES_BY_ID_CACHE, key = "#id")
    public CompanyResponse getCompanyById(UUID id) {
        Company company = findCompanyOrThrow(id);
        int activeVacanciesCount = vacancyApi.countActiveVacanciesByCompanyId(id);
        return companyMapper.toResponse(company, activeVacanciesCount);
    }

    @Override
    @Transactional(readOnly = true)
    // Normalize filter keys (trimmed lowercase or 'ALL') so blank and omitted searches share cache entries.
    @Cacheable(
            value = CacheConfig.COMPANIES_LIST_CACHE,
            key = "#name == null || #name.isBlank() ? 'ALL' : #name.trim().toLowerCase()"
    )
    public List<CompanySummaryResponse> getCompanies(String name) {
        List<Company> companies;
        if (name != null && !name.isBlank()) {
            companies = companyRepository.findByNameContainingIgnoreCase(name.trim());
        } else {
            companies = companyRepository.findAll();
        }

        return companies.stream()
                .map(companyMapper::toSummaryResponse)
                .toList();
    }

    @Override
    // Evict both the single-company cache and all list caches since name or summary may change.
    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COMPANIES_BY_ID_CACHE, key = "#id"),
            @CacheEvict(value = CacheConfig.COMPANIES_LIST_CACHE, allEntries = true)
    })
    public CompanyResponse updateCompany(UUID id, UpdateCompanyRequest request) {
        Company company = findCompanyOrThrow(id);

        // Re-check name uniqueness only when the name actually changes (case-insensitively).
        if (!company.getName().equalsIgnoreCase(request.name())
                && companyRepository.existsByNameIgnoreCase(request.name())) {
            throw new DuplicateResourceException("Company with name '" + request.name() + "' already exists");
        }

        companyMapper.updateEntityFromRequest(request, company);
        Company saved = companyRepository.save(company);
        int activeVacanciesCount = vacancyApi.countActiveVacanciesByCompanyId(id);
        return companyMapper.toResponse(saved, activeVacanciesCount);
    }

    @Override
    // Evict both the single-company cache and all list caches upon deletion.
    @Caching(evict = {
            @CacheEvict(value = CacheConfig.COMPANIES_BY_ID_CACHE, key = "#id"),
            @CacheEvict(value = CacheConfig.COMPANIES_LIST_CACHE, allEntries = true),
            // vacancies of the company are removed by ON DELETE CASCADE, so cached copies must go too
            @CacheEvict(value = CacheConfig.VACANCIES_BY_ID_CACHE, allEntries = true)
    })
    public void deleteCompany(UUID id) {
        Company company = findCompanyOrThrow(id);

        companyRepository.delete(company);
    }

    private Company findCompanyOrThrow(UUID id) {
        return companyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Company", id));
    }
}
