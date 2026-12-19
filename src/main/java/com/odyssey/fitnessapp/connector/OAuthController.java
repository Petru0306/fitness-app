package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.auth.PasswordSignIn;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The OAuth 2.1 part of the AI connector, only as much as MCP clients need: discovery, one page to
 * sign in and agree, the authorization code with PKCE, rotated refresh tokens. The apps are public
 * clients from a fixed list ({@link ConnectorClient}), so there is no registration.
 *
 * <p>Signing in and agreeing are one form, posted with the password: there is no browser session,
 * hence no cookie and nothing for another site to ride on.
 */
@RestController
public class OAuthController {

    private static final Pattern CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Pattern VERIFIER = Pattern.compile("[A-Za-z0-9._~-]{43,128}");
    private static final int MAX_STATE = 2_000;

    private final ConnectorSettings settings;
    private final ConnectorGrantService grants;
    private final PasswordSignIn passwordSignIn;

    public OAuthController(ConnectorSettings settings, ConnectorGrantService grants, PasswordSignIn passwordSignIn) {
        this.settings = settings;
        this.grants = grants;
        this.passwordSignIn = passwordSignIn;
    }

    @GetMapping({ConnectorSettings.RESOURCE_METADATA_PATH,
            ConnectorSettings.RESOURCE_METADATA_PATH + ConnectorSettings.MCP_PATH})
    public Map<String, Object> resourceMetadata() {
        requireEnabled();
        return Map.of(
                "resource", settings.mcpUrl(),
                "resource_name", "Odyssey",
                "authorization_servers", List.of(settings.issuer()),
                "bearer_methods_supported", List.of("header"),
                "scopes_supported", scopeValues());
    }

    @GetMapping("/.well-known/oauth-authorization-server")
    public Map<String, Object> serverMetadata() {
        requireEnabled();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("issuer", settings.issuer());
        metadata.put("authorization_endpoint", settings.issuer() + "/oauth/authorize");
        metadata.put("token_endpoint", settings.issuer() + "/oauth/token");
        metadata.put("response_types_supported", List.of("code"));
        metadata.put("response_modes_supported", List.of("query"));
        metadata.put("grant_types_supported", List.of("authorization_code", "refresh_token"));
        metadata.put("code_challenge_methods_supported", List.of("S256"));
        metadata.put("token_endpoint_auth_methods_supported", List.of("none"));
        metadata.put("client_id_metadata_document_supported", true);
        metadata.put("authorization_response_iss_parameter_supported", true);
        metadata.put("scopes_supported", scopeValues());
        return metadata;
    }

    /** A valid authorization request. */
    record AuthorizationRequest(ConnectorClient client, String state, String codeChallenge, Set<ConnectorScope> scopes) {
    }

    @GetMapping("/oauth/authorize")
    public ResponseEntity<String> showConsent(@RequestParam MultiValueMap<String, String> params) {
        requireEnabled();
        return withRequest(params, request -> page(HttpStatus.OK, request, ConsentPage.render(request, "",
                EnumSet.of(ConnectorScope.TRAINING_READ, ConnectorScope.PLANS_WRITE), null)));
    }

    @PostMapping(path = "/oauth/authorize", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<String> decide(@RequestParam MultiValueMap<String, String> params, HttpServletRequest http) {
        requireEnabled();
        return withRequest(params, request -> {
            if (!"allow".equals(params.getFirst("decision"))) {
                return redirect(request.client(), request.state(), "error", "access_denied");
            }
            Set<ConnectorScope> chosen = ConnectorScope.parse(params.getOrDefault("grant", List.of()));
            chosen.retainAll(request.scopes());
            chosen.add(ConnectorScope.TRAINING_READ);

            String email = Optional.ofNullable(params.getFirst("email")).orElse("").strip();
            String password = Optional.ofNullable(params.getFirst("password")).orElse("");
            return switch (passwordSignIn.attempt(email, password, http.getRemoteAddr())) {
                case PasswordSignIn.Success success -> redirect(request.client(), request.state(), "code",
                        grants.approve(success.user().getId(), request.client(), chosen, request.codeChallenge(),
                                request.client().redirectUri()));
                case PasswordSignIn.WrongCredentials wrong -> page(HttpStatus.UNAUTHORIZED, request,
                        ConsentPage.render(request, email, chosen, "Emailul sau parola nu sunt corecte."));
                case PasswordSignIn.Blocked blocked -> page(HttpStatus.TOO_MANY_REQUESTS, request,
                        ConsentPage.render(request, email, chosen, "Prea multe încercări greșite. Încearcă din nou peste "
                                + (blocked.seconds() + 59) / 60 + " min."));
            };
        });
    }

    @PostMapping(path = "/oauth/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Map<String, Object>> token(@RequestParam MultiValueMap<String, String> params) {
        requireEnabled();
        Optional<ConnectorClient> client = ConnectorClient.byClientId(single(params, "client_id"));
        if (client.isEmpty()) {
            return tokenError(HttpStatus.UNAUTHORIZED, "invalid_client");
        }
        if (wrongResource(params)) {
            return tokenError(HttpStatus.BAD_REQUEST, "invalid_target");
        }
        Optional<ConnectorGrantService.Tokens> tokens;
        switch (String.valueOf(single(params, "grant_type"))) {
            case "authorization_code" -> {
                String code = single(params, "code");
                String redirectUri = single(params, "redirect_uri");
                String verifier = single(params, "code_verifier");
                if (code == null || redirectUri == null || verifier == null || !VERIFIER.matcher(verifier).matches()) {
                    return tokenError(HttpStatus.BAD_REQUEST, "invalid_request");
                }
                tokens = grants.exchangeCode(client.get(), code, redirectUri, verifier);
            }
            case "refresh_token" -> {
                String refreshToken = single(params, "refresh_token");
                if (refreshToken == null) {
                    return tokenError(HttpStatus.BAD_REQUEST, "invalid_request");
                }
                tokens = grants.refresh(client.get(), refreshToken);
            }
            default -> {
                return tokenError(HttpStatus.BAD_REQUEST, "unsupported_grant_type");
            }
        }
        return tokens.map(t -> ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(Map.<String, Object>of(
                        "access_token", t.accessToken(),
                        "token_type", "Bearer",
                        "expires_in", t.accessTtl().toSeconds(),
                        "refresh_token", t.refreshToken(),
                        "scope", ConnectorScope.join(t.scopes()))))
                .orElseGet(() -> tokenError(HttpStatus.BAD_REQUEST, "invalid_grant"));
    }

    private interface Handler {
        ResponseEntity<String> handle(AuthorizationRequest request);
    }

    /**
     * An unknown app or return address stops on our own page: redirecting there would hand the
     * browser to whoever made the link. Any other mistake is reported back to the app.
     */
    private ResponseEntity<String> withRequest(MultiValueMap<String, String> params, Handler handler) {
        ConnectorClient client = ConnectorClient.byClientId(single(params, "client_id")).orElse(null);
        if (client == null || !client.redirectUri().equals(single(params, "redirect_uri"))) {
            return html(HttpStatus.BAD_REQUEST, "'none'").body(ConsentPage.renderUnknownApp());
        }
        String state = single(params, "state");
        if (state != null && state.length() > MAX_STATE) {
            return redirect(client, null, "error", "invalid_request");
        }
        if (!"code".equals(single(params, "response_type"))) {
            return redirect(client, state, "error", "unsupported_response_type");
        }
        String challenge = single(params, "code_challenge");
        if (challenge == null || !CHALLENGE.matcher(challenge).matches()
                || !"S256".equals(single(params, "code_challenge_method"))) {
            return redirect(client, state, "error", "invalid_request");
        }
        if (wrongResource(params)) {
            return redirect(client, state, "error", "invalid_target");
        }
        String scope = single(params, "scope");
        Set<ConnectorScope> scopes = scope == null ? EnumSet.noneOf(ConnectorScope.class)
                : ConnectorScope.parse(Arrays.asList(scope.split(" ")));
        if (scopes.isEmpty()) {
            scopes = EnumSet.allOf(ConnectorScope.class);
        }
        return handler.handle(new AuthorizationRequest(client, state, challenge, scopes));
    }

    private ResponseEntity<String> redirect(ConnectorClient client, String state, String name, String value) {
        UriComponentsBuilder target = UriComponentsBuilder.fromUriString(client.redirectUri())
                .queryParam(name, "{value}").queryParam("iss", "{iss}");
        Map<String, Object> values = new LinkedHashMap<>(Map.of("value", value, "iss", settings.issuer()));
        if (state != null) {
            target.queryParam("state", "{state}");
            values.put("state", state);
        }
        URI location = target.encode().buildAndExpand(values).toUri();
        // 303: the browser must not post the password on to the app.
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(location)
                .header("Referrer-Policy", "no-referrer").build();
    }

    private static ResponseEntity<String> page(HttpStatus status, AuthorizationRequest request, String body) {
        return html(status, "'self' " + request.client().redirectOrigin()).body(body);
    }

    private static ResponseEntity.BodyBuilder html(HttpStatus status, String formAction) {
        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; "
                        + "frame-ancestors 'none'; form-action " + formAction)
                .header("Referrer-Policy", "no-referrer");
    }

    private static ResponseEntity<Map<String, Object>> tokenError(HttpStatus status, String error) {
        return ResponseEntity.status(status).header(HttpHeaders.CACHE_CONTROL, "no-store").body(Map.of("error", error));
    }

    /** Tokens only ever open this connector, so leaving the resource out is fine, naming another isn't. */
    private boolean wrongResource(MultiValueMap<String, String> params) {
        return params.getOrDefault("resource", List.of()).stream().anyMatch(r -> !r.equals(settings.mcpUrl()));
    }

    /** Null when missing or repeated: OAuth parameters may appear only once. */
    private static String single(MultiValueMap<String, String> params, String name) {
        List<String> values = params.get(name);
        return values == null || values.size() != 1 ? null : values.getFirst();
    }

    private static List<String> scopeValues() {
        return Arrays.stream(ConnectorScope.values()).map(ConnectorScope::value).toList();
    }

    private void requireEnabled() {
        if (!settings.enabled()) {
            throw new ResourceNotFoundException("The AI connector is off");
        }
    }
}
