-- Classificação das empresas-alvo (porte e segmento). A prioridade continua em companies.priority
-- (1 = alta, 2 = média, 3 = padrão). Os valores vêm de company-classification.csv, aplicado no startup.
-- Compatível com H2 (modo PostgreSQL) e PostgreSQL.
ALTER TABLE companies ADD COLUMN IF NOT EXISTS size_tier VARCHAR(20);
ALTER TABLE companies ADD COLUMN IF NOT EXISTS segment VARCHAR(100);

