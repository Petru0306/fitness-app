package com.odyssey.fitnessapp.connector;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.ZoneId;

/** Where the connector lives. Off (every endpoint answers 404) until a public address is set. */
@Component
public class ConnectorSettings {

    static final String MCP_PATH = "/mcp";
    static final String RESOURCE_METADATA_PATH = "/.well-known/oauth-protected-resource";

    private final String publicUrl;
    private final ZoneId timeZone;

    public ConnectorSettings(@Value("${app.connector.public-url}") String publicUrl,
                             @Value("${app.connector.time-zone}") ZoneId timeZone) {
        this.publicUrl = publicUrl.strip();
        this.timeZone = timeZone;
        if (enabled()) {
            URI uri = URI.create(this.publicUrl);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !uri.getRawPath().isEmpty()) {
                throw new IllegalArgumentException("app.connector.public-url must look like https://host");
            }
        }
    }

    public boolean enabled() {
        return !publicUrl.isEmpty();
    }

    /** The OAuth issuer; clients compare it character by character. */
    public String issuer() {
        return publicUrl;
    }

    /** The address the user adds in the AI app, and the resource the tokens are for. */
    public String mcpUrl() {
        return publicUrl + MCP_PATH;
    }

    String resourceMetadataUrl() {
        return publicUrl + RESOURCE_METADATA_PATH + MCP_PATH;
    }

    public ZoneId timeZone() {
        return timeZone;
    }
}
