-- Long-lived sessions on phones: a short-lived JWT for requests plus a refresh token, stored
-- here so it can be revoked (sign-out, theft). Only a SHA-256 of the token is kept.
-- Every refresh rotates the token: the old row is marked used and a new one joins the same
-- family (one family = one sign-in on one device). Presenting a used token again means it was
-- copied, and the whole family is revoked (with a short grace for a retried, lost response).
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id   UUID        NOT NULL,
    token_hash  CHAR(64)    NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    replaced_by UUID,
    revoked_at  TIMESTAMPTZ
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
