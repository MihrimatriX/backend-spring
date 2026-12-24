-- Şifre sıfırlama ve e-posta doğrulama kodları (docs/API_CONTRACT.md §5.7). Kodun kendisi değil karması saklanır.
CREATE TABLE IF NOT EXISTS user_security_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose VARCHAR(32) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_user_security_tokens_user_purpose ON user_security_tokens (user_id, purpose);
