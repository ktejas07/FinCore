package com.fincore.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Central Spring Security configuration defining password hashing, CORS, headers, and stateless JWT auth.
 *
 * <p><b>Previous Flow:</b> Loaded during Spring Boot startup from {@code FincoreApplication},
 * receiving the {@link JwtAuthenticationConverter} bean from {@link JwtAuthenticationConfig} and
 * allowed origins from {@code fincore.cors.allowed-origins} in {@code application.properties}.
 *
 * <p><b>Current Responsibility:</b>
 * <ul>
 *   <li>Provides {@link BCryptPasswordEncoder} (cost factor 12) for passwords and OTP hashes.</li>
 *   <li>Enables CORS with credentials and exposes {@code X-Correlation-ID} for the React client.</li>
 *   <li>Disables CSRF (safe for stateless Bearer JWT APIs) and adds hardening headers:
 *       {@code X-Content-Type-Options}, {@code X-Frame-Options: DENY}, {@code Referrer-Policy: no-referrer},
 *       and HSTS (1 year, includeSubDomains).</li>
 *   <li>Uses {@link SessionCreationPolicy#STATELESS}, permits public auth/registration endpoints,
 *       and requires a valid JWT on every other route while enabling {@code @EnableMethodSecurity}
 *       for {@code @PreAuthorize} checks.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Validates incoming JWTs using {@code JwtConfig}'s {@code JwtDecoder} and
 * {@link JwtAuthenticationConfig}'s converter, then forwards authorized requests to
 * {@code DispatcherServlet} (and {@link WebConfig}'s interceptors/controllers).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationConverter jwtAuthenticationConverter;
    private final String allowedOrigins;

    public SecurityConfig(
            JwtAuthenticationConverter jwtAuthenticationConverter,
            @Value("${fincore.cors.allowed-origins:http://localhost:5173}") String allowedOrigins) {
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
        this.allowedOrigins = allowedOrigins;
    }

    // Cost factor 12 balances strong brute-force resistance with acceptable login/OTP latency.
    // Reused by AuthService, CustomerService, and OtpService.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    // Allows configured frontend origins (default http://localhost:5173) to send Bearer tokens,
    // cookies (refresh token), and read the X-Correlation-ID response header.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Correlation-ID"));
        config.setExposedHeaders(List.of("X-Correlation-ID"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    // Stateless JWT SecurityFilterChain: hardens HTTP headers, opens auth endpoints, secures the rest.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers
                .contentTypeOptions(Customizer.withDefaults())
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31_536_000))
            )
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/customers/register",
                    "/api/auth/login",
                    "/api/auth/login/otp/send",
                    "/api/auth/login/otp/verify",
                    "/api/auth/refresh",
                    "/api/auth/logout",
                    "/api/auth/verify-registration",
                    "/api/auth/resend-verification",
                    "/api/auth/forgot-password",
                    "/api/auth/reset-password"
                ).permitAll()
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/auth/sandbox-inbox"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
            );

        return http.build();
    }
}
