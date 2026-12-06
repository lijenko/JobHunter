-- Etapa 3 (plano SaaS): radar diário e métricas do piloto.
-- Compatível com H2 (modo PostgreSQL) e PostgreSQL.

-- Clique no link oficial da candidatura (métrica do piloto: "cliques no link oficial")
ALTER TABLE user_job_states ADD COLUMN IF NOT EXISTS apply_clicked_at TIMESTAMP WITH TIME ZONE;

-- Resumo diário individual (as melhores vagas novas num horário escolhido)
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS digest_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS digest_hour INTEGER DEFAULT 8 NOT NULL;
ALTER TABLE user_settings ADD COLUMN IF NOT EXISTS last_digest_at TIMESTAMP WITH TIME ZONE;

-- O resumo diário cobre várias vagas: notificação sem vaga única
ALTER TABLE notifications ALTER COLUMN job_id DROP NOT NULL;
