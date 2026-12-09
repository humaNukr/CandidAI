package ua.edu.ukma.candidai.common.security.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import ua.edu.ukma.candidai.common.security.jwt.JwtAuthenticationFilter;
import ua.edu.ukma.candidai.common.security.jwt.JwtValidatorService;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfiguration {

    // Precedes OpenAPI (3) and Web (4) chains so /api/** always uses stateless JWT + ProblemDetail.
    public static final int CHAIN_ORDER = 2;

    /**
     * CSRF protection is disabled deliberately: the REST API is stateless and authenticates with a JWT sent in the
     * Authorization header, which browsers never attach automatically (unlike cookies), so CSRF is not applicable.
     */
    @Bean
    @Order(CHAIN_ORDER)
    @SuppressWarnings("java:S4502")
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtValidatorService jwtValidatorService,
            UserDetailsService userDetailsService,
            AuthenticationEntryPoint authEntryPoint,
            AccessDeniedHandler accessDeniedHandler) throws Exception {

        // Instantiate directly instead of @Component so JwtAuthenticationFilter only runs on /api/**.
        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(
                jwtValidatorService,
                userDetailsService,
                authEntryPoint
        );

        return http
                .securityMatcher("/api/**")
                // Stateless Bearer auth is immune to browser CSRF; enable CSRF only on cookie-based Web chain.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/vacancies/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
