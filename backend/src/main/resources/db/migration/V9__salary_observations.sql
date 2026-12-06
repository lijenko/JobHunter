-- Amostras de salário divulgado (base da estimativa salarial). Uma por vaga; ficam 180 dias, mesmo depois que a
-- vaga sai do sistema pela retenção de 30 dias. Compatível com H2 (modo PostgreSQL) e PostgreSQL.
CREATE TABLE IF NOT EXISTS salary_observations (
    job_id        UUID PRIMARY KEY,
    company_name  VARCHAR(150),
    title         VARCHAR(300) NOT NULL,
    career_track  VARCHAR(40),
    seniority     VARCHAR(30),
    contract_type VARCHAR(20),
    location      VARCHAR(300),
    amount_min    INTEGER NOT NULL,
    amount_max    INTEGER NOT NULL,
    url           VARCHAR(2000),
    observed_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_salary_obs_observed ON salary_observations (observed_at);

-- Começa com o que já foi coletado
INSERT INTO salary_observations (job_id, company_name, title, career_track, seniority, contract_type, location,
                                 amount_min, amount_max, url, observed_at, updated_at)
SELECT j.id, c.name, j.title, j.career_track, j.seniority, j.contract_type, j.location,
       j.salary_min, COALESCE(j.salary_max, j.salary_min), j.apply_url, j.first_seen_at, j.last_seen_at
FROM jobs j LEFT JOIN companies c ON c.id = j.company_id
WHERE j.salary_min IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM salary_observations o WHERE o.job_id = j.id);
