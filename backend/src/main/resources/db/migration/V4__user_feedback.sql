-- Etapa 0 (plano SaaS): feedback do usuário sobre as vagas = conjunto rotulado para medir a qualidade
-- do ranking (Precision@5/@10, rejeições por motivo). Guarda um retrato da vaga e do score no momento
-- do rótulo, para o conjunto sobreviver à remoção da vaga pela retenção.

CREATE TABLE IF NOT EXISTS user_feedback (
    id                UUID PRIMARY KEY,
    user_id           UUID          NOT NULL,
    job_id            UUID          NOT NULL,
    label             VARCHAR(20)   NOT NULL,
    reason            VARCHAR(30),
    free_text         VARCHAR(1000),
    job_title         VARCHAR(300)  NOT NULL,
    company_name      VARCHAR(150),
    score_at_label    INTEGER,
    devsecops_at_label INTEGER,
    visible_at_label  BOOLEAN       NOT NULL,
    scoring_version   VARCHAR(20),
    profile_version   INTEGER,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_user_feedback_user_job UNIQUE (user_id, job_id),
    CONSTRAINT fk_user_feedback_user FOREIGN KEY (user_id) REFERENCES app_users (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS ix_user_feedback_user ON user_feedback (user_id, updated_at);
