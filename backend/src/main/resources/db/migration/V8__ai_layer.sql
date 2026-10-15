-- Camada de IA: leitura estruturada da vaga (global, uma vez por conteúdo) e registro de cada chamada.
-- Compatível com H2 (modo PostgreSQL) e PostgreSQL.

-- Leitura da IA aplicada à vaga (JSON validado). Vale enquanto ai_content_hash = content_hash.
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS ai_insight VARCHAR(8000);
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS ai_content_hash VARCHAR(64);
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS ai_analyzed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS ai_failures INTEGER DEFAULT 0 NOT NULL;

-- Chamadas de IA (cache por input_hash, custo em tokens, falhas). Leitura de currículo é do usuário.
ALTER TABLE ai_analyses ADD COLUMN IF NOT EXISTS user_id UUID;
CREATE INDEX IF NOT EXISTS ix_ai_analyses_created_at ON ai_analyses (created_at);
CREATE INDEX IF NOT EXISTS ix_ai_analyses_user ON ai_analyses (user_id);
