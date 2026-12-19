package com.odyssey.fitnessapp.connector;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * The connector's own security, ahead of the app's. {@code /mcp} only accepts connector tokens (a
 * phone's JWT is refused), and connector tokens mean nothing to the rest of the API.
 */
@Configuration
public class ConnectorSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain mcpFilterChain(HttpSecurity http, ConnectorSettings settings, ConnectorGrantService grants)
            throws Exception {
        http
                .securityMatcher(ConnectorSettings.MCP_PATH)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Not a bean: Spring Boot would also register it for every other address.
                .addFilterBefore(new ConnectorTokenFilter(settings, grants), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain oauthFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/oauth/authorize", "/oauth/token", "/.well-known/oauth-authorization-server",
                        ConnectorSettings.RESOURCE_METADATA_PATH,
                        ConnectorSettings.RESOURCE_METADATA_PATH + ConnectorSettings.MCP_PATH)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
