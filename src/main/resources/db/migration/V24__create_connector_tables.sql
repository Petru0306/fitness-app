-- AI connector (specificatii-app-fitness.md, section 12, F8): which AI apps may reach an account
-- and with what permissions. Connector tokens are separate from the phone's: they only open /mcp.

-- One consent: this user lets this app in, with these scopes, until revoked.
CREATE TABLE connector_grants (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- One of the known apps (ConnectorClient); nothing else can ask for access.
    client_key   VARCHAR(20) NOT NULL,
    scopes       TEXT[] NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    -- NULL until the app exchanges the authorization code: not a connection yet.
    activated_at TIMESTAMPTZ,
    last_used_at TIMESTAMPTZ,
    revoked_at   TIMESTAMPTZ
);

CREATE INDEX idx_connector_grants_user ON connector_grants (user_id);

-- Authorization codes, access tokens and refresh tokens: random values, only their SHA-256 stored.
CREATE TABLE connector_tokens (
    id             UUID PRIMARY KEY,
    grant_id       UUID NOT NULL REFERENCES connector_grants (id) ON DELETE CASCADE,
    kind           VARCHAR(10) NOT NULL CHECK (kind IN ('code', 'access', 'refresh')),
    token_hash     CHAR(64) NOT NULL UNIQUE,
    created_at     TIMESTAMPTZ NOT NULL,
    expires_at     TIMESTAMPTZ NOT NULL,
    -- Codes and refresh tokens work once; presenting a used one again revokes the grant.
    used_at        TIMESTAMPTZ,
    -- The refresh token that took over, for an app that lost the answer and retries.
    replaced_by    UUID,
    -- Codes only: what the exchange has to prove (PKCE, S256).
    code_challenge VARCHAR(43),
    redirect_uri   VARCHAR(255),
    CHECK (kind <> 'code' OR (code_challenge IS NOT NULL AND redirect_uri IS NOT NULL))
);

CREATE INDEX idx_connector_tokens_grant ON connector_tokens (grant_id);
