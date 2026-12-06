# Job Hunter

[![CI](https://github.com/lijenko/JobHunter/actions/workflows/ci.yml/badge.svg)](https://github.com/lijenko/JobHunter/actions/workflows/ci.yml)

Aplicação que coleta vagas de tecnologia em várias fontes, calcula a aderência de cada vaga ao perfil do usuário e
avisa pelo Telegram quando aparece algo relevante. Também acompanha as candidaturas em um Kanban.

Projeto pessoal, usado no dia a dia para a minha própria busca de emprego, e laboratório de práticas DevSecOps
(pipeline com gates de segurança e infraestrutura AWS em Terraform).

## Funcionalidades

- Coleta a cada 15 minutos de LinkedIn, Gupy, Greenhouse, Ashby, Workday, Vagas.com, InfoJobs e páginas de carreira,
  com deduplicação entre fontes, histórico de versões e encerramento automático de vagas.
- Score de 0 a 100 por usuário com seis critérios (técnica, carreira, senioridade, remuneração, empresa e local) e a
  explicação de cada nota.
- Radar diário, alertas no Telegram, resumo diário por Telegram ou e-mail.
- Leitura opcional das vagas e do currículo por LLM (API compatível com OpenAI), com cache e orçamento diário de tokens.
- Estimativa salarial a partir de vagas comparáveis que divulgaram salário.
- Multiusuário com isolamento de dados, login com senha (BCrypt) ou Google, CSRF, limite de tentativas,
  exportação e exclusão de conta (LGPD).

## Stack

| Camada | Tecnologias |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, OAuth2 Client), Flyway, Jsoup, PDFBox |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS |
| Banco | PostgreSQL 17 (H2 em arquivo para desenvolvimento) |
| Testes | JUnit 5, MockMvc, Vitest, Testing Library |
| Entrega | Docker multi-stage, GitHub Actions, Terraform (AWS ECS Fargate, RDS, ALB, WAF) |

## Executando

Requisitos: Java 21 e Node.js 22.

```powershell
Copy-Item .env.example .env   # preencha ADMIN_PASSWORD e, se quiser alertas, TELEGRAM_*
.\run.ps1                     # gera o frontend e sobe o backend em http://localhost:8080/app/
```

Com Docker (aplicação + PostgreSQL):

```bash
cp .env.example .env          # defina DB_PASSWORD e ADMIN_PASSWORD
docker compose up -d --build
```

Variáveis disponíveis em [`.env.example`](.env.example).

## Pipeline DevSecOps

Todo push e pull request passa pelo workflow [`ci.yml`](.github/workflows/ci.yml). O job **Quality gate** só fica
verde se todas as etapas passarem e é o check obrigatório da branch `main` (ruleset em
[`.github/rulesets/main.json`](.github/rulesets/main.json)). Com ele vermelho, o pull request não pode ser mergeado;
só o administrador do repositório pode ignorar a regra.

```mermaid
flowchart LR
    PR[Push / PR] --> B[Backend<br/>testes]
    PR --> F[Frontend<br/>tipos, testes, build]
    PR --> S[SAST<br/>Semgrep]
    PR --> G[Segredos<br/>gitleaks]
    PR --> D[SCA<br/>Dependency Review<br/>Trivy fs, npm audit]
    PR --> I[IaC<br/>terraform validate<br/>Checkov, Trivy config]
    B --> IMG[Imagem Docker<br/>Trivy image]
    F --> IMG
    IMG --> Z[DAST<br/>OWASP ZAP baseline]
    B & F & S & G & D & I & IMG & Z --> Q{Quality gate}
    Q -->|verde| M[Merge na main]
    Q -->|vermelho| X[Merge bloqueado]
```

| Etapa | Ferramenta | Quando falha | OWASP Top 10 (2025) |
|---|---|---|---|
| SAST | Semgrep (`p/java`, `p/typescript`, `p/react`, `p/owasp-top-ten`, `p/dockerfile`) | Achado de severidade ERROR | A01 Controle de acesso, A05 Injeção, A04 Falhas criptográficas |
| Segredos | gitleaks (histórico completo), secret scanning e push protection do GitHub | Qualquer credencial no código ou no histórico | A04 Falhas criptográficas, A07 Falhas de autenticação |
| SCA | Dependency Review (PR), Trivy fs, npm audit | Dependência com CVE alta ou crítica com correção disponível | A03 Cadeia de suprimentos de software |
| SCA agendado | OWASP Dependency-Check ([`dependency-check.yml`](.github/workflows/dependency-check.yml)) | CVSS ≥ 7 (semanal e a cada mudança no `pom.xml`) | A03 Cadeia de suprimentos de software |
| Atualizações | Dependabot agrupado por ecossistema | — | A03 Cadeia de suprimentos de software |
| Contêiner | Trivy na imagem final | CVE alta ou crítica corrigível no SO ou nas bibliotecas (exceções justificadas em [`.trivyignore`](.trivyignore)) | A03 Cadeia de suprimentos, A02 Configuração incorreta |
| DAST | OWASP ZAP baseline na aplicação rodando | Falta de CSP, X-Frame-Options ou X-Content-Type-Options ([`.zap/rules.tsv`](.zap/rules.tsv)) | A02 Configuração incorreta, A05 Injeção (XSS) |
| IaC | `terraform validate`, Checkov, Trivy config | Recurso sem criptografia, público ou sem logs | A02 Configuração incorreta, A09 Falhas de log e alerta |

Controles na própria aplicação: CSRF com cookie e header, sessão com cookie `HttpOnly` e `SameSite=Strict`, BCrypt,
limite de tentativas de login, Content-Security-Policy no app React, `Referrer-Policy` e `Permissions-Policy`,
console do H2 desligado por padrão.

O Dependency-Check precisa de uma chave gratuita da NVD no secret `NVD_API_KEY`. Sem ela a NVD limita as requisições
e a base não baixa, então o workflow só registra um aviso e não faz a análise.

## Infraestrutura (AWS)

[`infra/terraform`](infra/terraform) descreve o ambiente de produção:

```mermaid
flowchart LR
    U[Usuário] -->|HTTPS| WAF[AWS WAF] --> ALB[ALB<br/>subnets públicas]
    ALB --> ECS[ECS Fargate<br/>subnets privadas]
    ECS --> RDS[(RDS PostgreSQL<br/>criptografado)]
    ECS -->|NAT| NET[Portais de vagas,<br/>Telegram, OpenAI]
    ECS -.-> SM[Secrets Manager]
    ECS -.-> CW[CloudWatch Logs<br/>KMS]
```

- VPC com subnets públicas (só o ALB) e privadas (tasks e banco), flow logs e security groups encadeados.
- ALB com TLS 1.3, redirecionamento de HTTP para HTTPS, logs de acesso e WAF com regras gerenciadas e rate limit no login.
- ECS Fargate com sistema de arquivos somente leitura, usuário sem privilégios e segredos injetados do Secrets Manager.
- RDS PostgreSQL privado, criptografado com KMS, SSL obrigatório, senha gerenciada pela AWS, backups e deletion protection.
- ECR com tags imutáveis e scan no push.

```bash
cd infra/terraform
cp backend.hcl.example backend.hcl && cp terraform.tfvars.example terraform.tfvars
terraform init -backend-config=backend.hcl
terraform plan
```

## Testes

```powershell
cd backend;  mvn test                      # JUnit, MockMvc, H2 em memória, sem rede
cd frontend; npm run typecheck; npm test   # TypeScript e Vitest
```

