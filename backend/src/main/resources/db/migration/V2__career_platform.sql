-- AI Job Hunter: perfil do candidato, matching multicritério, histórico de vagas,
-- salários, candidaturas, análises de IA e auditoria.

ALTER TABLE jobs ADD COLUMN IF NOT EXISTS archived BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS discarded BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS devsecops_score INTEGER;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS career_track VARCHAR(40);
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS opportunity_type VARCHAR(20);
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS salary_min INTEGER;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS salary_max INTEGER;
ALTER TABLE jobs ADD COLUMN IF NOT EXISTS contract_type VARCHAR(20);

CREATE INDEX IF NOT EXISTS ix_jobs_company_id ON jobs (company_id);
CREATE INDEX IF NOT EXISTS ix_jobs_source_id ON jobs (source_id);

CREATE TABLE IF NOT EXISTS candidate_profiles (
    id                   UUID PRIMARY KEY,
    full_name            VARCHAR(150),
    headline             VARCHAR(300),
    summary              VARCHAR(5000),
    career_goal          VARCHAR(1000),
    target_roles         VARCHAR(4000),
    preferred_locations  VARCHAR(2000),
    accepted_work_modes  VARCHAR(100),
    min_salary           INTEGER,
    accept_international BOOLEAN DEFAULT FALSE NOT NULL,
    languages            VARCHAR(500),
    version              INTEGER NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS skills (
    id               UUID PRIMARY KEY,
    profile_id       UUID NOT NULL,
    name             VARCHAR(100) NOT NULL,
    proficiency      VARCHAR(20) NOT NULL,
    years_experience INTEGER,
    source           VARCHAR(20) NOT NULL,
    evidence         VARCHAR(500),
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_skills_profile_id ON skills (profile_id);

CREATE TABLE IF NOT EXISTS work_experiences (
    id          UUID PRIMARY KEY,
    profile_id  UUID NOT NULL,
    company     VARCHAR(150) NOT NULL,
    title       VARCHAR(150) NOT NULL,
    start_date  DATE,
    end_date    DATE,
    current_job BOOLEAN DEFAULT FALSE NOT NULL,
    description VARCHAR(5000),
    source      VARCHAR(20) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_work_experiences_profile_id ON work_experiences (profile_id);

CREATE TABLE IF NOT EXISTS resumes (
    id             UUID PRIMARY KEY,
    profile_id     UUID NOT NULL,
    file_name      VARCHAR(255) NOT NULL,
    content_type   VARCHAR(100),
    size_bytes     BIGINT NOT NULL,
    extracted_text VARCHAR(200000),
    text_hash      VARCHAR(64),
    uploaded_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_resumes_profile_id ON resumes (profile_id);

CREATE TABLE IF NOT EXISTS job_posting_versions (
    id           UUID PRIMARY KEY,
    job_id       UUID NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    title        VARCHAR(300) NOT NULL,
    description  VARCHAR(20000),
    location     VARCHAR(300),
    captured_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_job_posting_versions_job_id ON job_posting_versions (job_id);

CREATE TABLE IF NOT EXISTS job_matches (
    id               UUID PRIMARY KEY,
    job_id           UUID NOT NULL,
    profile_version  INTEGER NOT NULL,
    scoring_version  VARCHAR(20) NOT NULL,
    total_score      INTEGER NOT NULL,
    devsecops_score  INTEGER,
    career_track     VARCHAR(40),
    opportunity_type VARCHAR(20),
    result_hash      VARCHAR(64) NOT NULL,
    breakdown        VARCHAR(30000) NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_job_matches_job_id ON job_matches (job_id);

CREATE TABLE IF NOT EXISTS salary_estimates (
    id              UUID PRIMARY KEY,
    job_id          UUID NOT NULL,
    status          VARCHAR(20) NOT NULL,
    method          VARCHAR(60) NOT NULL,
    confidence      VARCHAR(20) NOT NULL,
    sample_size     INTEGER NOT NULL,
    market_min      INTEGER,
    market_max      INTEGER,
    likely_min      INTEGER,
    likely_max      INTEGER,
    suggested_ask   INTEGER,
    contract_type   VARCHAR(20),
    notes           VARCHAR(2000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_salary_estimates_job_id ON salary_estimates (job_id);

CREATE TABLE IF NOT EXISTS salary_sources (
    id            UUID PRIMARY KEY,
    estimate_id   UUID NOT NULL,
    source_type   VARCHAR(30) NOT NULL,
    reference_job UUID,
    description   VARCHAR(500) NOT NULL,
    url           VARCHAR(2000),
    amount_min    INTEGER,
    amount_max    INTEGER,
    observed_at   TIMESTAMP WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS ix_salary_sources_estimate_id ON salary_sources (estimate_id);

CREATE TABLE IF NOT EXISTS applications (
    id                 UUID PRIMARY KEY,
    job_id             UUID,
    company_name       VARCHAR(150) NOT NULL,
    job_title          VARCHAR(300) NOT NULL,
    apply_url          VARCHAR(2000),
    status             VARCHAR(30) NOT NULL,
    applied_at         TIMESTAMP WITH TIME ZONE,
    salary_expectation INTEGER,
    negotiated_salary  INTEGER,
    recruiter_name     VARCHAR(150),
    recruiter_contact  VARCHAR(300),
    next_step          VARCHAR(500),
    next_step_at       TIMESTAMP WITH TIME ZONE,
    reminder_sent      BOOLEAN DEFAULT FALSE NOT NULL,
    notes              VARCHAR(10000),
    feedback           VARCHAR(5000),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_applications_job_id ON applications (job_id);

CREATE TABLE IF NOT EXISTS application_events (
    id             UUID PRIMARY KEY,
    application_id UUID NOT NULL,
    type           VARCHAR(30) NOT NULL,
    from_status    VARCHAR(30),
    to_status      VARCHAR(30),
    description    VARCHAR(5000),
    occurred_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_application_events_application_id ON application_events (application_id);

CREATE TABLE IF NOT EXISTS ai_analyses (
    id              UUID PRIMARY KEY,
    job_id          UUID,
    analysis_type   VARCHAR(40) NOT NULL,
    prompt_id       VARCHAR(60) NOT NULL,
    prompt_version  VARCHAR(20) NOT NULL,
    model           VARCHAR(100) NOT NULL,
    profile_version INTEGER,
    input_hash      VARCHAR(64) NOT NULL,
    status          VARCHAR(30) NOT NULL,
    output          VARCHAR(60000),
    error           VARCHAR(2000),
    input_tokens    INTEGER,
    output_tokens   INTEGER,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_ai_analyses_job_id ON ai_analyses (job_id);
CREATE INDEX IF NOT EXISTS ix_ai_analyses_input_hash ON ai_analyses (input_hash);

CREATE TABLE IF NOT EXISTS audit_log (
    id          UUID PRIMARY KEY,
    action      VARCHAR(60) NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id   VARCHAR(64),
    details     VARCHAR(4000),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_audit_log_created_at ON audit_log (created_at);
