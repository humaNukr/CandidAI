package ua.edu.ukma.candidai.common.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring Cache abstraction backed by {@link ConcurrentMapCacheManager}: plain in-heap ConcurrentHashMaps.
 *
 * <ul>
 *   <li>{@value #VACANCIES_BY_ID_CACHE}: vacancy UUID -> VacancyResponse (VacancyServiceImpl).</li>
 *   <li>{@value #COMPANIES_BY_ID_CACHE}: company UUID -> CompanyResponse incl. activeVacanciesCount.</li>
 *   <li>{@value #COMPANIES_LIST_CACHE}: normalized name filter (or 'ALL') -> company summaries.</li>
 * </ul>
 * Limitations: no TTL and no size limit (entries live until evicted or restart), and the cache is local to
 * each JVM, so with several instances an eviction on one node does not reach the others. Production-grade
 * alternatives would be Caffeine (TTL/size) or Redis (shared).
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String VACANCIES_BY_ID_CACHE = "vacanciesById";
    public static final String COMPANIES_BY_ID_CACHE = "companiesById";
    public static final String COMPANIES_LIST_CACHE = "companiesList";

    // Restrict cache names explicitly so typos in @Cacheable fail fast instead of creating ad-hoc caches.
    @Bean
    public CacheManager cacheManager() {
        return new ConcurrentMapCacheManager(
                VACANCIES_BY_ID_CACHE,
                COMPANIES_BY_ID_CACHE,
                COMPANIES_LIST_CACHE
        );
    }
}
