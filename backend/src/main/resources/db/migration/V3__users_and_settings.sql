-- Preparação para SaaS: usuários, configurações de vagas por usuário e dono dos dados.
-- Por enquanto há um único usuário (o dono, criado no startup a partir de ADMIN_USERNAME).

CREATE TABLE IF NOT EXISTS app_users (
    id           UUID PRIMARY KEY,
    email        VARCHAR(200) NOT NULL,
    display_name VARCHAR(150),
    role         VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_app_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS user_settings (
    id                          UUID PRIMARY KEY,
    user_id                     UUID NOT NULL,
    allowed_seniorities         VARCHAR(200)  NOT NULL,
    include_unknown_seniority   BOOLEAN       NOT NULL,
    allowed_work_modes          VARCHAR(100)  NOT NULL,
    include_unknown_work_mode   BOOLEAN       NOT NULL,
    onsite_locations            VARCHAR(2000),
    include_metro_region        BOOLEAN       NOT NULL,
    remote_scope                VARCHAR(20)   NOT NULL,
    eligible_affirmative_groups VARCHAR(500),
    allowed_tracks              VARCHAR(1000) NOT NULL,
    hide_operational            BOOLEAN       NOT NULL,
    min_score                   INTEGER       NOT NULL,
    excluded_keywords           VARCHAR(4000),
    excluded_companies          VARCHAR(4000),
    version                     INTEGER       NOT NULL,
    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_user_settings_user UNIQUE (user_id)
);

-- Por que a vaga está oculta (score baixo ou regra das configurações). Nulo = visível.
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS hidden_reason VARCHAR(1000);

-- Dono dos dados (preenchido com o usuário principal no startup).
ALTER TABLE candidate_profiles ADD COLUMN IF NOT EXISTS user_id UUID;
ALTER TABLE applications ADD COLUMN IF NOT EXISTS user_id UUID;
CREATE INDEX IF NOT EXISTS ix_candidate_profiles_user_id ON candidate_profiles (user_id);
CREATE INDEX IF NOT EXISTS ix_applications_user_id ON applications (user_id);
