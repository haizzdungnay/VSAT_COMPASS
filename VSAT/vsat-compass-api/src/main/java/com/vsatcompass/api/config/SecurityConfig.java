package com.vsatcompass.api.config;

import com.vsatcompass.api.security.filter.JwtAuthenticationFilter;
import com.vsatcompass.api.security.filter.RateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationEntryPoint restAuthenticationEntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/json;charset=UTF-8");
            // JSON shape matches ApiResponse.error() with @JsonInclude(NON_NULL):
            // null fields (data, message) are omitted; only error + timestamp emitted.
            String body = String.format(
                    "{\"error\":{\"code\":\"AUTH_UNAUTHORIZED\",\"message\":\"Vui lòng đăng nhập\"},\"timestamp\":\"%s\"}",
                    Instant.now().toString());
            response.getWriter().write(body);
        };
    }

    @Bean
    public AccessDeniedHandler restAccessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType("application/json;charset=UTF-8");
            String body = String.format(
                    "{\"error\":{\"code\":\"AUTH_FORBIDDEN\",\"message\":\"Bạn không có quyền thực hiện hành động này\"},\"timestamp\":\"%s\"}",
                    Instant.now().toString());
            response.getWriter().write(body);
        };
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // HSTS — instruct browsers to always use HTTPS
            .headers(headers -> headers
                .httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31536000) // 1 year
                )
            )
            .authorizeHttpRequests(auth -> auth
                // Public endpoints — only truly unauthenticated endpoints; /auth/me and /auth/me/password require Bearer
                .requestMatchers(HttpMethod.GET, "/").permitAll()
                .requestMatchers("/auth/login", "/auth/register", "/auth/refresh", "/auth/logout").permitAll()
                .requestMatchers("/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers(HttpMethod.GET, "/subjects/**").permitAll()
                .requestMatchers("/admissions/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/exams/*/download-bundle").hasRole("STUDENT")
                .requestMatchers(HttpMethod.GET, "/exams", "/exams/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/exam-windows").permitAll()
                .requestMatchers("/practice/**").hasRole("STUDENT")
                .requestMatchers("/ai/**").hasAnyRole("STUDENT", "CONTENT_ADMIN", "SUPER_ADMIN")
                .requestMatchers(HttpMethod.POST, "/tickets").hasRole("STUDENT")
                .requestMatchers("/leaderboard/**").hasRole("STUDENT")

                // Actuator — health only (restricted by management.endpoints config)
                .requestMatchers("/actuator/health").permitAll()

                // Admin endpoints
                .requestMatchers("/admin/tickets/**").hasAnyRole("CONTENT_ADMIN", "SUPER_ADMIN")
                .requestMatchers("/admin/users/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/admin/audit-logs/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/admin/configs/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/admin/**").hasAnyRole("CONTENT_ADMIN", "SUPER_ADMIN")

                // Collaborator endpoints
                .requestMatchers("/collaborator/**").hasAnyRole("COLLABORATOR", "CONTENT_ADMIN", "SUPER_ADMIN")

                // Import endpoints
                .requestMatchers("/import/**").hasAnyRole("COLLABORATOR", "CONTENT_ADMIN", "SUPER_ADMIN")

                // Everything else requires authentication
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(restAuthenticationEntryPoint())
                .accessDeniedHandler(restAccessDeniedHandler())
            )
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.asList(allowedOrigins.split(","));
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
