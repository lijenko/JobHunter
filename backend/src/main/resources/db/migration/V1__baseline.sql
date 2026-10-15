-- Baseline: schema existente antes do Flyway (antes gerado por ddl-auto=update).
-- Bancos já existentes são marcados nesta versão via baseline-on-migrate e não executam este script.

CREATE TABLE IF NOT EXISTS companies (
    id          UUID PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    slug        VARCHAR(150) NOT NULL UNIQUE,
    website_url VARCHAR(255),
    careers_url VARCHAR(255),
    category    VARCHAR(50),
    priority    INTEGER NOT NULL,
    active      BOOLEAN NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS job_sources (
    id                       UUID PRIMARY KEY,
    company_id               UUID NOT NULL,
    name                     VARCHAR(150) NOT NULL,
    source_type              VARCHAR(50) NOT NULL,
    endpoint_url             VARCHAR(2000) NOT NULL,
    configuration            VARCHAR(2000),
    polling_interval_seconds INTEGER NOT NULL,
    next_run_at              TIMESTAMP WITH TIME ZONE,
    last_success_at          TIMESTAMP WITH TIME ZONE,
    last_failure_at          TIMESTAMP WITH TIME ZONE,
    consecutive_failures     INTEGER NOT NULL,
    active                   BOOLEAN NOT NULL,
    priority                 BOOLEAN DEFAULT FALSE,
    circuit_open_until       TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS collection_runs (
    id            UUID PRIMARY KEY,
    source_id     UUID NOT NULL,
    started_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at   TIMESTAMP WITH TIME ZONE,
    success       BOOLEAN NOT NULL,
    jobs_found    INTEGER NOT NULL,
    new_jobs      INTEGER NOT NULL,
    updated_jobs  INTEGER NOT NULL,
    error_code    VARCHAR(100),
    error_message VARCHAR(2000)
);

CREATE TABLE IF NOT EXISTS jobs (
    id               UUID PRIMARY KEY,
    company_id       UUID NOT NULL,
    source_id        UUID NOT NULL,
    external_id      VARCHAR(255),
    title            VARCHAR(300) NOT NULL,
    normalized_title VARCHAR(300),
    description      VARCHAR(20000),
    apply_url        VARCHAR(2000) NOT NULL,
    source_url       VARCHAR(2000),
    location         VARCHAR(300),
    work_mode        VARCHAR(30),
    seniority        VARCHAR(30),
    published_at     TIMESTAMP WITH TIME ZONE,
    first_seen_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at        TIMESTAMP WITH TIME ZONE,
    status           VARCHAR(30) NOT NULL,
    identity_hash    VARCHAR(64) NOT NULL,
    content_hash     VARCHAR(64) NOT NULL,
    match_score      INTEGER,
    salary_info      VARCHAR(200),
    contract_info    VARCHAR(200),
    benefits         VARCHAR(500),
    favorite         BOOLEAN NOT NULL,
    notified         BOOLEAN NOT NULL,
    urgent           BOOLEAN DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS ix_jobs_identity_hash ON jobs (identity_hash);
CREATE INDEX IF NOT EXISTS ix_jobs_status ON jobs (status);
CREATE INDEX IF NOT EXISTS ix_jobs_first_seen_at ON jobs (first_seen_at);

CREATE TABLE IF NOT EXISTS notifications (
    id              UUID PRIMARY KEY,
    job_id          UUID NOT NULL,
    message         VARCHAR(10000) NOT NULL,
    status          VARCHAR(30) NOT NULL,
    attempts        INTEGER NOT NULL,
    next_attempt_at TIMESTAMP WITH TIME ZONE,
    delivered_at    TIMESTAMP WITH TIME ZONE,
    last_error      VARCHAR(2000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
