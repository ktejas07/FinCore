
package com.fincore.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

/**
 * Configures how JWT role claims are mapped into Spring Security {@code GrantedAuthority} objects.
 *
 * <p><b>Previous Flow:</b> Loaded during Spring Boot startup from {@code FincoreApplication} and
 * injected into {@link SecurityConfig}.
 *
 * <p><b>Current Responsibility:</b> By default Spring Security reads the {@code "scope"} claim with
 * a {@code "SCOPE_"} prefix. This bean switches it to read FinCore's custom {@code "roles"} JWT
 * claim and prepend {@code "ROLE_"} so {@code @PreAuthorize("hasRole('CUSTOMER')")} (which checks
 * for {@code ROLE_CUSTOMER}) works accurately.
 *
 * <p><b>Next Flow:</b> Plugged into {@link SecurityConfig#securityFilterChain}'s
 * {@code oauth2ResourceServer().jwt(...)} configuration for every authenticated API request.
 */
@Configuration
public class JwtAuthenticationConfig {

    // Maps JWT claim "roles": ["CUSTOMER"] -> Spring Security authority "ROLE_CUSTOMER".
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }
}
