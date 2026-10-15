-- Etapa 1 (plano SaaS): vagas globais + avaliação e estado POR USUÁRIO, notificações por usuário,
-- login real (senha/Google), tokens de redefinição de senha, consentimento para dados sensíveis.
-- Compatível com H2 (modo PostgreSQL) e PostgreSQL.

-- Avaliação materializada por usuário (só para vagas que passam no pré-filtro ou que o usuário marcou)
CREATE TABLE IF NOT EXISTS user_job_matches (
    user_id          UUID         NOT NULL,
    job_id           UUID         NOT NULL,
    score            INTEGER      NOT NULL,
    devsecops_score  INTEGER,
    visible          BOOLEAN      NOT NULL,
    hidden_reason    VARCHAR(1000),
    urgent           BOOLEAN      NOT NULL,
    profile_version  INTEGER      NOT NULL,
    settings_version INTEGER      NOT NULL,
    scoring_version  VARCHAR(20)  NOT NULL,
    calculated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_user_job_matches PRIMARY KEY (user_id, job_id),
    CONSTRAINT fk_ujm_user FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE,
    CONSTRAINT fk_ujm_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS ix_ujm_user_visible_score ON user_job_matches (user_id, visible, score);

-- Estado individual (antes em colunas de jobs)
CREATE TABLE IF NOT EXISTS user_job_states (
    user_id     UUID    NOT NULL,
    job_id      UUID    NOT NULL,
    favorite    BOOLEAN NOT NULL,
    discarded   BOOLEAN NOT NULL,
    seen_at     TIMESTAMP WITH TIME ZONE,
    notified_at TIMESTAMP WITH TIME ZONE,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_user_job_states PRIMARY KEY (user_id, job_id),
    CONSTRAINT fk_ujs_user FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE,
    CONSTRAINT fk_ujs_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS ix_ujs_user_flags ON user_job_states (user_id, favorite, discarded);

-- Colunas legadas de estado individual em jobs: deixam de ser usadas (mantidas para rollback; removidas
-- numa migração futura). Defaults garantem que novas vagas possam ser gravadas sem preenchê-las.
ALTER TABLE jobs ALTER COLUMN favorite SET DEFAULT FALSE;
ALTER TABLE jobs ALTER COLUMN notified SET DEFAULT FALSE;
ALTER TABLE jobs ALTER COLUMN archived SET DEFAULT FALSE;
ALTER TABLE jobs ALTER COLUMN discarded SET DEFAULT FALSE;
ALTER TABLE jobs ALTER COLUMN urgent SET DEFAULT FALSE;

-- Histórico de avaliações por usuário
ALTER TABLE job_matches ADD COLUMN IF NOT EXISTS user_id UUID;
CREATE INDEX IF NOT EXISTS ix_job_matches_user_job ON job_matches (user_id, job_id);

-- Notificações por usuário, com deduplicação por usuário/canal/vaga
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS user_id UUID;
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS channel VARCHAR(20);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS kind VARCHAR(20);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS dedupe_key VARCHAR(200);
CREATE UNIQUE INDEX IF NOT EXISTS uk_notifications_dedupe ON notifications (dedupe_key);
CREATE INDEX IF NOT EXISTS ix_notifications_user ON notifications (user_id, created_at);

-- Login real
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(100);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS google_subject VARCHAR(100);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS enabled BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMP WITH TIME ZONE;
CREATE UNIQUE INDEX IF NOT EXISTS uk_app_users_google ON app_users (google_subject);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_password_reset_token UNIQUE (token_hash),
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE
);

-- Configurações: consentimento para dados sensíveis (grupos de vagas afirmativas) e canal do usuário
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS sensitive_consent_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS telegram_chat_id VARCHAR(100);
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS notifications_enabled BOOLEAN DEFAULT TRUE NOT NULL;
-- Escolhas feitas antes do consentimento explícito (instância de um usuário só): o dono marcou os grupos
-- conscientemente; registra a data da última alteração como consentimento.
UPDATE user_settings SET sensitive_consent_at = updated_at
 WHERE sensitive_consent_at IS NULL AND eligible_affirmative_groups IS NOT NULL AND eligible_affirmative_groups <> '';
