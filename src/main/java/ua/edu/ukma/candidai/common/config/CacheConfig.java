package ua.edu.ukma.candidai.common.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
