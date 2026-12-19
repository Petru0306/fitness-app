package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** The phone's "connected apps": which AI apps have access to this account, and ending it. */
@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    /** {@code mcpUrl}: the address to add in the AI app; null when the connector is off on this server. */
    public record ConnectionsResponse(String mcpUrl, List<ConnectionResponse> connections) {
    }

    public record ConnectionResponse(UUID id, String app, List<String> scopes, OffsetDateTime connectedAt,
                                     OffsetDateTime lastUsedAt) {
    }

    private final ConnectorSettings settings;
    private final ConnectorGrantService grants;

    public ConnectionController(ConnectorSettings settings, ConnectorGrantService grants) {
        this.settings = settings;
        this.grants = grants;
    }

    @GetMapping
    public ConnectionsResponse list(@AuthenticationPrincipal UserPrincipal principal) {
        return new ConnectionsResponse(settings.enabled() ? settings.mcpUrl() : null,
                grants.connections(principal.getId()).stream()
                        .map(c -> new ConnectionResponse(c.id(), c.client().displayName(),
                                c.scopes().stream().map(ConnectorScope::value).toList(), c.connectedAt(), c.lastUsedAt()))
                        .toList());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> disconnect(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        grants.disconnect(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
