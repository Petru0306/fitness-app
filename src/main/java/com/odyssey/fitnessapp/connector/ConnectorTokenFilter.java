package com.odyssey.fitnessapp.connector;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;

/** Lets a request to the MCP server through only with a live connector token; 401 says where to get one. */
class ConnectorTokenFilter extends OncePerRequestFilter {

    static final String ACCESS_ATTRIBUTE = ConnectorTokenFilter.class.getName() + ".access";

    private static final String BEARER_PREFIX = "Bearer ";

    private final ConnectorSettings settings;
    private final ConnectorGrantService grants;

    ConnectorTokenFilter(ConnectorSettings settings, ConnectorGrantService grants) {
        this.settings = settings;
        this.grants = grants;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!settings.enabled()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        boolean presented = header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length());
        Optional<ConnectorGrantService.Access> access = presented
                ? grants.authenticate(header.substring(BEARER_PREFIX.length()).strip()) : Optional.empty();
        if (access.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer " + (presented ? "error=\"invalid_token\", " : "")
                    + "resource_metadata=\"" + settings.resourceMetadataUrl() + "\", scope=\""
                    + ConnectorScope.join(EnumSet.copyOf(Arrays.asList(ConnectorScope.values()))) + "\"");
            return;
        }
        request.setAttribute(ACCESS_ATTRIBUTE, access.get());
        chain.doFilter(request, response);
    }
}
