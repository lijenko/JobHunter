-- Termos de uso e política de privacidade: versão aceita por cada conta (LGPD: prova do aceite).
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS terms_version VARCHAR(20);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS terms_accepted_at TIMESTAMP WITH TIME ZONE;
