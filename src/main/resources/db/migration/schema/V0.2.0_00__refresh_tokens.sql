-- Refresh tokens: opaque, stored hashed, rotated on each use, grouped by login ("family").

-- Never used, and too small for a JWT anyway.
ALTER TABLE users DROP COLUMN refresh_token;

-- Embedded in every access token: bumping it revokes all the user's access tokens at once.
ALTER TABLE users ADD COLUMN token_version int4 NOT NULL DEFAULT 0;

CREATE TABLE refresh_tokens
(
    id                int8                     NOT NULL,
    user_id           int8                     NOT NULL
        CONSTRAINT refresh_tokens_user_id_fk REFERENCES users (id) ON DELETE CASCADE,
    -- SHA-256 of the token, hex encoded: the token itself is never stored.
    token_hash        VARCHAR(64)              NOT NULL,
    family_id         UUID                     NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    family_expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at        TIMESTAMP WITH TIME ZONE NULL,
    replaced_by_id    int8                     NULL,
    CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id),
    CONSTRAINT refresh_tokens_token_hash_uk UNIQUE (token_hash)
);

CREATE INDEX refresh_tokens_family_id_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_id_idx ON refresh_tokens (user_id);

CREATE SEQUENCE refresh_tokens_id_seq INCREMENT BY 50 START 1;
