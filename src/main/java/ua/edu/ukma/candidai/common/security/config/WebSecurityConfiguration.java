package ua.edu.ukma.candidai.common.security.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.SessionManagementConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.session.HttpSessionEventPublisher;

/**
 * Security filter chain for browser interface (Thymeleaf views and static web resources).
 * Handles all requests not intercepted by /api/** (JWT) or OpenAPI chains.
 */
@Configuration(proxyBeanMethods = false)
public class WebSecurityConfiguration {

    // Catch-all chain (4) for stateful browser sessions with CSRF protection enabled by default.
    private static final int CHAIN_ORDER = 4;

    private static final String ADMIN = "ADMIN";
    private static final String RECRUITER = "RECRUITER";
    private static final String TECH_LEAD = "TECH_LEAD";
    private static final String CANDIDATE = "CANDIDATE";
    private static final String VACANCIES = "/vacancies";

    @Bean
    @Order(CHAIN_ORDER)
    public SecurityFilterChain webFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/login",
                                "/register",
                                "/css/**",
                                "/webjars/**",
                                "/favicon.ico",
                                "/error"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", VACANCIES).permitAll()
                        .requestMatchers("/vacancies/*/apply").hasRole(CANDIDATE)
                        .requestMatchers("/vacancies/*/applications").hasAnyRole(TECH_LEAD, RECRUITER, ADMIN)
                        // Listed before /applications/* so candidates can view their own applications list.
                        .requestMatchers(HttpMethod.GET, "/applications/my").hasRole(CANDIDATE)
                        .requestMatchers(HttpMethod.GET, "/applications/*", "/applications/*/resume")
                            .hasAnyRole(TECH_LEAD, RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.POST, "/applications/*/feedbacks")
                            .hasAnyRole(TECH_LEAD, RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.POST, "/applications/*/status")
                            .hasAnyRole(RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.GET, "/interviews/my").hasRole(CANDIDATE)
                        .requestMatchers("/interviews/**").hasAnyRole(TECH_LEAD, RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.GET, "/companies").authenticated()
                        .requestMatchers(HttpMethod.POST, "/companies").hasAnyRole(ADMIN, RECRUITER)
                        .requestMatchers("/companies/*/edit", "/companies/*/delete").hasRole(ADMIN)
                        .requestMatchers("/assessments/**").hasAnyRole(ADMIN, RECRUITER)
                        .requestMatchers(HttpMethod.GET, "/vacancies/new").hasAnyRole(RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.POST, VACANCIES, "/vacancies/*/status").hasAnyRole(RECRUITER, ADMIN)
                        .requestMatchers(HttpMethod.POST, "/vacancies/*/delete").hasRole(ADMIN)
                        // Listed after /vacancies/new so static literal path matches before the wildcard.
                        .requestMatchers(HttpMethod.GET, "/vacancies/*").permitAll()
                        .requestMatchers("/admin/**").hasRole(ADMIN)
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl(VACANCIES, false))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("CANDIDAI_SESSION_ID", "JSESSIONID"))
                .sessionManagement(session -> session
                        // Migrate session ID on login to prevent session fixation; cap at one active session.
                        .sessionFixation(SessionManagementConfigurer.SessionFixationConfigurer::migrateSession)
                        .maximumSessions(1))
                .headers(headers -> headers
                        // Disallow inline scripts/styles and framing in Thymeleaf UI to mitigate XSS/clickjacking.
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; img-src 'self' data:; "
                                        + "script-src 'self'; style-src 'self'; frame-ancestors 'none'"))
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .build();
    }

    // Publishes container session destroy events so concurrent-session limits (maximumSessions) work.
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
