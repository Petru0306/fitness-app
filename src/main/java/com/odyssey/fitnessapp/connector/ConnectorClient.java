package com.odyssey.fitnessapp.connector;

import java.net.URI;
import java.util.Arrays;
import java.util.Optional;

/**
 * The AI apps allowed to ask for access. Each identifies itself by the address of its published
 * OAuth client metadata document (CIMD) and takes the answer at one fixed address. Both are written
 * here as published (checked 2026-12-19) rather than fetched: no other app can register, and the
 * server never downloads an address a stranger sends it.
 */
public enum ConnectorClient {
    CLAUDE("Claude", "Anthropic", "https://claude.ai/oauth/mcp-oauth-client-metadata",
            "https://claude.ai/api/mcp/auth_callback"),
    CHATGPT("ChatGPT", "OpenAI", "https://chatgpt.com/oauth/client.json",
            "https://chatgpt.com/connector_platform_oauth_redirect");

    private final String displayName;
    private final String company;
    private final String clientId;
    private final String redirectUri;

    ConnectorClient(String displayName, String company, String clientId, String redirectUri) {
        this.displayName = displayName;
        this.company = company;
        this.clientId = clientId;
        this.redirectUri = redirectUri;
    }

    public static Optional<ConnectorClient> byClientId(String clientId) {
        return Arrays.stream(values()).filter(c -> c.clientId.equals(clientId)).findFirst();
    }

    public static ConnectorClient fromDbValue(String value) {
        return valueOf(value.toUpperCase());
    }

    public String toDbValue() {
        return name().toLowerCase();
    }

    public String displayName() {
        return displayName;
    }

    public String company() {
        return company;
    }

    public String clientId() {
        return clientId;
    }

    public String redirectUri() {
        return redirectUri;
    }

    String redirectOrigin() {
        URI uri = URI.create(redirectUri);
        return uri.getScheme() + "://" + uri.getAuthority();
    }
}
