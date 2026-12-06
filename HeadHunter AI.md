# HeadHunter AI: documentação completa do sistema

> **HeadHunter AI** (código: `job-hunter`) é um headhunter pessoal: coleta vagas de tecnologia em várias
> fontes, normaliza, avalia a compatibilidade com o perfil e objetivo de carreira de cada usuário (evolução para
> **DevSecOps**), personaliza a visibilidade, envia alertas e acompanha candidaturas.

Documento de referência do estado **atual** do código (outubro/2026). Funcionalidades ainda não implementadas
estão marcadas como **planejado**. Nada aqui descreve comportamento que o código não tem.

---

## Sumário

1. [Visão geral](#1-visão-geral)
2. [Estado por funcionalidade](#2-estado-por-funcionalidade)
3. [Arquitetura](#3-arquitetura)
4. [Instalação e execução](#4-instalação-e-execução)
5. [Configuração](#5-configuração)
6. [Coleta de vagas](#6-coleta-de-vagas)
7. [Normalização e extração](#7-normalização-e-extração)
8. [Avaliação de compatibilidade (score)](#8-avaliação-de-compatibilidade-score)
9. [Configurações de vagas (filtros do usuário)](#9-configurações-de-vagas-filtros-do-usuário)
10. [Busca prioritária e alertas de URGÊNCIA](#10-busca-prioritária-e-alertas-de-urgência)
11. [Notificações](#11-notificações)
12. [Retenção, arquivamento e encerramento](#12-retenção-arquivamento-e-encerramento)
13. [Perfil do candidato e currículo](#13-perfil-do-candidato-e-currículo)
14. [Candidaturas (Kanban)](#14-candidaturas-kanban)
15. [Interfaces web](#15-interfaces-web)
16. [API REST](#16-api-rest)
17. [Modelo de dados](#17-modelo-de-dados)
18. [Rotinas de inicialização e agendadas](#18-rotinas-de-inicialização-e-agendadas)
19. [Segurança e privacidade](#19-segurança-e-privacidade)
20. [Testes](#20-testes)
21. [Operação e solução de problemas](#21-operação-e-solução-de-problemas)
22. [Limitações reais das fontes e dos dados salariais](#22-limitações-reais-das-fontes-e-dos-dados-salariais)
23. [Camada de IA (em construção)](#23-camada-de-ia-em-construção)
24. [Preparação para SaaS](#24-preparação-para-saas)
25. [Roadmap](#25-roadmap)
26. [Histórico de mudanças](#26-histórico-de-mudanças)
27. [Glossário](#27-glossário)

---

## 1. Visão geral

### O que o sistema faz

```
Coletar vagas → Normalizar → Deduplicar → Avaliar (score 0–100 + DevSecOps 0–100)
   → Personalizar por usuário → Notificar → Medir qualidade → Acompanhar candidaturas
```

- **Coleta** de cerca de 100 buscas e quadros de empresas (LinkedIn, Gupy, Greenhouse, Lever, Workday, Vagas.com,
  InfoJobs, oTrainee), a cada 15 minutos por fonte.
- **Avaliação explicável**: seis critérios com pesos configuráveis, evidências tiradas do texto da vaga,
  competências atendidas, ausentes e transferíveis, riscos e incertezas explícitas.
- **Base SaaS multiusuário**: vagas são globais; score, visibilidade, favorito, descarte, abertura, clique e
  notificação são por usuário.
- **Configurações por usuário**: nível, modalidade, cidades, áreas, vagas afirmativas com consentimento LGPD,
  score mínimo, termos e empresas excluídos, Telegram e resumo diário.
- **Radar no React** com as melhores vagas visíveis para cada conta, detalhe explicável, perfil/currículo,
  candidaturas e configurações.
- **Alertas por canal**, com destaque **🚨 URGÊNCIA** para vagas de entrada em empresas-alvo e resumo diário
  opcional das melhores vagas novas.
- **Feedback de qualidade**: 👍/👎 por vaga, motivos de rejeição e métricas como Precision@5/10/20 e acurácia
  par a par. O rótulo mede o ranking; não oculta a vaga.
- **Kanban de candidaturas** com linha do tempo, notas e lembretes. O sistema **nunca** se candidata por você.

### Objetivo de carreira que orienta o score

Consolidar engenharia de software e infraestrutura, com evolução para **DevSecOps** (DevOps, SRE, Platform,
Cloud, AppSec). Vagas que desviam dessa trajetória (operacionais, fora de tecnologia) perdem pontos mesmo que
sejam tecnicamente compatíveis.

---

## 2. Estado por funcionalidade

Legenda: ✅ pronto · 🟡 parcial · ⏳ planejado.

| Área (especificação) | Estado | Observações |
|---|---|---|
| Coleta automática de várias fontes | ✅ | LinkedIn, Gupy, Greenhouse, Lever, Workday, Vagas.com, HTML genérico |
| Busca manual | 🟡 | Coleta manual por fonte (`POST /admin/sources/{id}/collect`) e busca textual; sem busca livre em tempo real |
| Deduplicação entre fontes | ✅ | 3 níveis (seção 6.6) |
| Link original e fonte de cada vaga | ✅ | `applyUrl`, `sourceUrl`, `sourceId` |
| Histórico de alterações da descrição | ✅ | `job_posting_versions` |
| Detecção de vagas encerradas | ✅ | Feed completo (Greenhouse/Lever) e inatividade (demais) |
| Score multicritério explicável | ✅ | 6 critérios, pesos configuráveis, evidências |
| Score de alinhamento DevSecOps | ✅ | 0–100, por trilha + sinais; regra 2.1 reduz falsos positivos não-tech/suporte |
| Engenharia × operacional | ✅ | `OpportunityType` |
| Incerteza explícita | ✅ | Lista `uncertainties` em cada avaliação |
| Histórico/reavaliação ao mudar o perfil | ✅ | `job_matches`, `user_job_matches` e reavaliação automática |
| Configurações de vagas por usuário | ✅ | Tela React `/app/#/settings` + API |
| Feedback e métricas de qualidade | ✅ | `user_feedback`, 👍/👎, motivos, Precision@k e acurácia par a par |
| Perfil do candidato e importação de currículo | ✅ | API + tela React; sugestões do currículo exigem confirmação |
| Kanban de candidaturas | ✅ | Tela React com drag-and-drop, seletor acessível, painel lateral, linha do tempo e criação manual |
| Notificações Telegram | ✅ | Por usuário, com retry, deduplicação e resumo diário |
| Notificação por e-mail | ✅ | SMTP transacional quando `MAIL_HOST` existe; reset de senha e digest diário |
| Dashboard React completo | ✅ | Login, radar, lista, detalhe, perfil, candidaturas, conta e configurações |
| Camada de IA (análise da vaga, assistente) | 🟡 | Configuração, tabela e cliente OpenAI iniciados; **não ligada** (seção 23) |
| Estimativa salarial | 🟡 | Só interpreta salário divulgado; tabelas `salary_estimates`/`salary_sources` prontas, sem cálculo |
| Avaliação estratégica de empresas | 🟡 | Prioridade da empresa e lista banco/fintech/big tech; sem análise de maturidade |
| Multiusuário (SaaS) | ✅ | Usuários no banco, autenticação real, isolamento por usuário e estado de vaga individual |
| Docker / CI/CD | ✅ | Dockerfile multi-stage, Compose com PostgreSQL, GitHub Actions CI, Trivy, gitleaks e Dependabot |
| PostgreSQL | ✅ | Perfil `postgres`, script de setup e importação única do H2; H2 continua padrão local |

---

## 3. Arquitetura

### 3.1 Estilo

**Monólito modular** (um processo Spring Boot), organizado por domínio. Sem microsserviços. Cada módulo tem
camadas `domain` (entidades), `application` (regras e serviços), `infrastructure` (repositórios, clientes
externos) e `presentation` (controllers REST).

```
                         ┌──────────────────────────── Spring Boot (porta 8080) ───────────────────────────┐
  Fontes externas        │                                                                                  │
  LinkedIn, Gupy,  ──►   │  collection ──► job (normalização, dedup, versões, encerramento)                 │
  Greenhouse, Lever,     │       │                     │                                                    │
  Workday, Vagas.com,    │       ▼                     ▼                                                    │
  HTML                   │  matching (score, trilha, DevSecOps, urgência) ◄── profile (perfil, currículo)   │
                         │       │                                                                          │
                         │       ▼                                                                          │
                         │  personalization (match/estado por usuário) ◄── preferences/profile/account      │
                         │       │                                                                          │
                         │       ▼                                                                          │
  Telegram/e-mail ◄──────│  notification (outbox + worker + digest)   tracking (candidaturas/Kanban)        │
                         │                                                                                  │
  Navegador ◄───────────►│  REST /api/v1/**  ·  painel clássico (/)  ·  app React (/app)                     │
                         └──────────────────────────────────┬───────────────────────────────────────────────┘
                                                            │ JPA + Flyway
                                                     H2 (arquivo) ou PostgreSQL
```

### 3.2 Módulos (pacote `com.jobhunter`)

| Pacote | Responsabilidade |
|---|---|
| `collection` | Coletores por fonte (Strategy), fábrica de coletores, agendador, orquestração da ingestão |
| `job` | Entidade `Job`, normalização, extração de salário/benefícios, versões, retenção, encerramento, API de vagas |
| `company` | Empresas (inclui as descobertas pelos agregadores) |
| `source` | Fontes de coleta (endpoint, tipo, intervalo, circuit breaker, prioridade) |
| `matching` | Score multicritério, classificação de trilha, catálogo de tecnologias, busca prioritária, vagas afirmativas, histórico de avaliações |
| `preferences` | Configurações de vagas por usuário e o filtro que oculta/mostra |
| `personalization` | Materialização por usuário (`user_job_matches`) e estado individual (`user_job_states`) |
| `feedback` | Rótulos 👍/👎 e métricas de qualidade do ranking |
| `account` | Usuários (`app_users`), dono da instância, usuário da requisição, exportação/exclusão da conta, `/api/v1/me` |
| `auth` | Login, cadastro, Google OIDC, CSRF, rate limit e redefinição de senha |
| `profile` | Perfil do candidato, skills, experiências, importação de currículo |
| `tracking` | Candidaturas, eventos, lembretes |
| `notification` | Outbox de notificações, canais Telegram/e-mail, worker, templates e resumo diário |
| `salary` | Interpretação de salário divulgado (`SalaryParser`) |
| `ai` | Camada de IA (**em construção, fora do controle de versão**; seção 23) |
| `shared` | Segurança, HTTP seguro, auditoria, erros, seeds, runners de startup, frontend, migração H2→PostgreSQL |

### 3.3 Tecnologias

| Camada | Tecnologia |
|---|---|
| Backend | Java 21, Spring Boot 3.3.5 (Web, Data JPA, Validation, Security, Actuator) |
| Banco | H2 2.2 (arquivo, modo PostgreSQL) por padrão local; PostgreSQL via perfil `postgres` |
| Migrações | Flyway (`db/migration/V1..V7`) |
| Coleta/HTML | `java.net.http` (via `SafeHttpClient`), Jsoup 1.18, Jackson |
| Currículo | PDFBox 3.0.3 (PDF); leitura própria de DOCX (ZIP + XML) |
| Frontend | React 19, TypeScript 5.9, Vite 8, Tailwind CSS 4, React Router 7 (hash), Vitest 5 |
| Painel clássico | HTML + JS puro em `backend/src/main/resources/static/index.html` |
| Notificações | Telegram Bot API; SMTP transacional via Spring Mail quando configurado |
| Testes | JUnit 5, AssertJ, Spring Boot Test, MockMvc, Spring Security Test, Vitest |
| Infra | Docker multi-stage, Docker Compose, GitHub Actions, Trivy, gitleaks, Dependabot |

### 3.4 Estrutura de pastas

```
job_hunter/
├── HeadHunter AI.md            ← este documento
├── README.md                   ← guia rápido
├── run.ps1                     ← carrega .env, gera o frontend e sobe o backend
├── Dockerfile                  ← build multi-stage e imagem de runtime
├── docker-compose.yml          ← app + PostgreSQL 17
├── .dockerignore
├── .github/workflows/ci.yml    ← testes, build de imagem, scans
├── .github/dependabot.yml      ← Maven, npm, GitHub Actions e Docker
├── .env / .env.example         ← segredos locais (o .env nunca é versionado)
├── backend/
│   ├── pom.xml
│   ├── data/                   ← banco H2 (jobhunter.mv.db) — não versionado
│   └── src/
│       ├── main/java/com/jobhunter/...      (módulos da seção 3.2)
│       ├── main/resources/application.yml   (configuração)
│       ├── main/resources/application-postgres.yml
│       ├── main/resources/db/migration/     (Flyway V1..V7)
│       ├── main/resources/static/index.html (painel clássico)
│       └── test/java/...                    (testes)
└── frontend/
    ├── package.json, vite.config.ts, tsconfig.json, index.html
    ├── src/api/        (cliente HTTP e tipos da API)
    ├── src/components/ (Card, CheckboxCard, Toggle, TagInput, Button, layout)
    ├── src/lib/        (regras puras da tela + testes)
    ├── src/pages/      (login, radar, vagas, detalhe, perfil, candidaturas, conta, configurações)
    └── dist/app/       ← build servido em /app — não versionado
```

---

## 4. Instalação e execução

### 4.1 Requisitos

| Ferramenta | Versão | Observação |
|---|---|---|
| JDK | 21 | |
| Maven | 3.9.x | O projeto usa o Maven local em `.tools/apache-maven-3.9.9` (cai para `mvn` do PATH se não existir) |
| Node.js | ≥ 20.19 ou ≥ 22.12 | Testado com Node 24. Opcional: sem Node, só o painel clássico funciona |
| npm | 10+ | No Windows com política de scripts restrita, use `npm.cmd` |
| Docker | Compose v2 | Opcional; recomendado para subir app + PostgreSQL |

### 4.2 Primeira execução (Windows)

```powershell
# 1. Configure os segredos
Copy-Item .env.example .env
notepad .env        # ADMIN_USERNAME, ADMIN_PASSWORD, Telegram e, se quiser, PostgreSQL/Google/convite

# 2. Suba tudo (gera o frontend e inicia o backend)
.\run.ps1
```

O `run.ps1`:
1. carrega cada `CHAVE=valor` do `.env` como variável de ambiente do processo;
2. usa PostgreSQL automaticamente quando `DB_URL` existe; sem `DB_URL`, usa o H2 local
   `backend\data\jobhunter.mv.db`;
3. se houver `npm.cmd`: `npm install` (só na primeira vez) e `npm run build` em `frontend/`;
4. executa `mvn spring-boot:run` dentro de `backend/`.

### 4.3 Acesso

| Endereço | O quê |
|---|---|
| `http://localhost:8080/app/#/login` | Login do app React |
| `http://localhost:8080/app/#/radar` | Radar React (destino após login) |
| `http://localhost:8080/app/#/jobs` | Lista React |
| `http://localhost:8080/app/#/settings` | Configurações |
| `http://localhost:8080/` | Painel clássico: vagas, métricas de qualidade e administração |
| `http://localhost:8080/api/v1/...` | API REST (sessão do navegador ou HTTP Basic) |
| `http://localhost:8080/h2-console` | Console H2, só OWNER (JDBC URL: `jdbc:h2:file:./data/jobhunter`, usuário `sa`, senha vazia) |
| `http://localhost:8080/actuator/health` | Health check (público) |

O usuário dono vem de `ADMIN_USERNAME`. A senha dele vem de `ADMIN_PASSWORD`; trocar a variável troca a senha no
próximo start. Sem `ADMIN_PASSWORD`, uma senha aleatória é gerada a cada execução e aparece no log.

### 4.4 Desenvolvimento do frontend

```powershell
cd frontend
npm.cmd install
npm.cmd run dev        # http://localhost:5173/app/ — encaminha /api, /login e /logout para :8080
npm.cmd run typecheck  # checagem de tipos
npm.cmd test           # Vitest
npm.cmd run build      # gera dist/app (servido pelo backend em /app)
```

Faça login primeiro em `http://localhost:5173/app/#/login` para a sessão valer no Vite.

### 4.5 Testes e build do backend

```powershell
cd backend
..\.tools\apache-maven-3.9.9\bin\mvn.cmd test                 # todos os testes
..\.tools\apache-maven-3.9.9\bin\mvn.cmd -DskipTests package  # gera target/job-hunter-0.1.0.jar
java -jar target\job-hunter-0.1.0.jar                         # executa o jar
```

### 4.6 PostgreSQL (opcional, recomendado para SaaS)

```powershell
# Cria role + banco e grava DB_URL/DB_USERNAME/DB_PASSWORD no .env.
# Se a política do PowerShell bloquear scripts, use -ExecutionPolicy Bypass.
powershell -ExecutionPolicy Bypass -File .\scripts\setup-postgres.ps1

# Depois suba normalmente; run.ps1 ativa o perfil postgres quando encontra DB_URL.
.\run.ps1
```

Parâmetros úteis do setup: `-PgHost`, `-Port`, `-SuperUser`, `-Database`, `-AppUser`. O `psql` pede a senha do
superusuário; a senha do usuário da aplicação é aleatória e fica no `.env`, preservando as outras linhas.

### 4.7 Importação única do H2 para PostgreSQL

```powershell
.\run.ps1 -MigrateFromH2
.\run.ps1 -MigrateFromH2 -Overwrite   # apaga o destino antes de importar
```

O `run.ps1 -MigrateFromH2` copia `backend\data\jobhunter.mv.db` para
`backend\data\backup\jobhunter-<timestamp>.mv.db` e importa a partir dessa cópia; o H2 original fica intacto.
A importação roda como estratégia do Flyway, antes do JPA, runners e schedulers. Ela:
- leva a cópia H2 até a mesma versão Flyway do destino;
- copia tabelas em ordem de chave estrangeira, só colunas existentes nos dois bancos;
- remove caracteres NUL, usa uma transação, confere contagem por tabela e reajusta sequências;
- não roda se o destino já tiver dados, exceto com `-Overwrite` (`MIGRATE_OVERWRITE=true`).

Validação feita com PostgreSQL 17 e uma cópia real: **20.841 linhas em 23 tabelas**, com 235 vagas visíveis
iguais ao H2.

### 4.8 Docker Compose

```powershell
Copy-Item .env.example .env
notepad .env        # DB_PASSWORD é obrigatório para o Postgres do Compose
docker compose up -d --build
```

O `docker-compose.yml` sobe:
- **`db`**: `postgres:17-alpine`, senha em `DB_PASSWORD`, healthcheck `pg_isready` e volume `pgdata`;
- **`app`**: imagem construída do repositório, `env_file .env`, `SPRING_PROFILES_ACTIVE=postgres`,
  `DB_URL=jdbc:postgresql://db:5432/jobhunter`, porta `${APP_PORT:-8080}:8080`.

Para importar o H2 local no primeiro start do container, monte `./backend/data` em `/app/data` e defina
`MIGRATE_FROM_H2=/app/data/jobhunter.mv.db`. O volume de dados H2 dentro da imagem é `/app/data`.

O `Dockerfile` é multi-stage:
1. `node:22-alpine`: `npm ci` e build do React;
2. `maven:3.9-eclipse-temurin-21`: package do backend;
3. `eclipse-temurin:21-jre-alpine`: runtime com usuário não-root `app`, `FRONTEND_DIST=file:/app/frontend/`,
   healthcheck em `/actuator/health` e `JAVA_OPTS` padrão
   `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`.

---

## 5. Configuração

### 5.1 Variáveis de ambiente (`.env`)

| Variável | Obrigatória | Uso |
|---|---|---|
| `ADMIN_USERNAME` | recomendada | Usuário de login e e-mail do **dono** da instância (padrão `lijenko@admin.com`) |
| `ADMIN_PASSWORD` | recomendada | Senha do OWNER; trocar a variável troca a senha no próximo start |
| `AUTH_REGISTRATION_ENABLED` | não | Liga/desliga cadastro por senha (padrão `true`) |
| `AUTH_INVITE_CODE` | não | Se preenchida, cadastro exige esse código |
| `AUTH_LOG_RESET_LINKS` | não | `true` registra link de redefinição no log quando não há e-mail configurado |
| `APP_BASE_URL` | não | Base dos links (`http://localhost:8080` por padrão); usado em Google, reset e digest |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | não | Liga login Google OIDC; redirect `{APP_BASE_URL}/login/oauth2/code/google` |
| `TELEGRAM_BOT_TOKEN` | para Telegram | Token do bot (BotFather) |
| `TELEGRAM_CHAT_ID` | fallback | Chat padrão do OWNER; cada usuário pode ter `telegram_chat_id` próprio |
| `SPRING_PROFILES_ACTIVE` | não | `postgres` para usar PostgreSQL; `run.ps1` define automaticamente quando há `DB_URL` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | com PostgreSQL | Conexão PostgreSQL |
| `MIGRATE_FROM_H2`, `MIGRATE_FROM_H2_USERNAME`, `MIGRATE_FROM_H2_PASSWORD`, `MIGRATE_OVERWRITE` | migração | Importação única H2→PostgreSQL (normalmente via `.\run.ps1 -MigrateFromH2`) |
| `APP_OPERATOR_NAME`, `APP_CONTACT_EMAIL` | recomendada para SaaS | Operador e contato do titular exibidos nos termos e na política de privacidade |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_STARTTLS` | não | SMTP transacional; sem `MAIL_HOST` fica desligado. Porta padrão 587, STARTTLS padrão `true` |
| `FRONTEND_DIST` | não | Pasta do build do frontend (padrão `file:../frontend/dist/`) |
| `AI_ENABLED`, `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL`, `AI_DAILY_TOKEN_BUDGET`, `AI_AUTO_ANALYZE` | não | Camada de IA (ainda não ligada; seção 23) |

### 5.2 `application.yml`, bloco a bloco (`job-hunter.*`)

| Chave | Padrão | Efeito |
|---|---|---|
| `security.username` / `security.password` | `${ADMIN_USERNAME}` / `${ADMIN_PASSWORD}` | Dono da instância; senha sincronizada no banco pelo `OwnerCredentialsBootstrap` |
| `auth.registration-enabled` / `auth.invite-code` | `true` / vazio | Cadastro aberto ou fechado por convite |
| `auth.reset-token-minutes` | `30` | Validade do token de redefinição de senha |
| `auth.log-reset-links` | `false` | Registra o link de reset no log quando não há SMTP |
| `auth.app-base-url` | `http://localhost:8080` | Base para links do app, reset, Google e digest |
| `auth.max-attempts` / `auth.attempt-window-minutes` | `10` / `15` | Rate limiting de login, cadastro e redefinição |
| `auth.google-client-id` / `auth.google-client-secret` | vazio | Login Google desligado quando vazios |
| `legal.operator-name` / `legal.contact-email` | vazio | Operador e contato do titular exibidos nas páginas legais |
| `mail.host/port/username/password/from/starttls` | vazio / `587` / `true` | SMTP transacional (`spring-boot-starter-mail`), ligado só com `MAIL_HOST`; timeouts de conexão/leitura/escrita de 10 s |
| `migration.*` | vazio | Importação H2→PostgreSQL |
| `scheduler.dispatcher-delay-ms` | `30000` | Intervalo do despachante de coletas (verifica fontes vencidas) |
| `matching.minimum-notification-score` | `60` | Score mínimo para notificar |
| `matching.weights.technical/career/seniority/compensation/company/location` | `30/25/15/15/10/5` | Pesos do score (normalizados se não somarem 100) |
| `closure.stale-after-days` | `21` | Vaga de busca não vista há N dias = encerrada |
| `closure.worker-delay-ms` | `21600000` (6 h) | Ciclo da verificação de inatividade |
| `salary.min-samples` / `salary.lookback-days` | `3` / `180` | Reservado para a estimativa salarial (ainda não usada) |
| `ai.*` | desligada | Camada de IA (seção 23) |
| `retention.enabled` | `true` | Liga a limpeza |
| `retention.max-age-days` | `30` | Vagas publicadas há mais de N dias são removidas |
| `retention.keep-favorites` | `true` | Favoritas nunca são removidas |
| `retention.worker-delay-ms` | `86400000` (24 h) | Ciclo da limpeza |
| `priority-search.enabled` | `true` | Liga a busca prioritária/URGÊNCIA |
| `priority-search.min-score` | `60` | Score mínimo para URGÊNCIA |
| `priority-search.max-age-days` | `30` | Idade máxima para alerta urgente |
| `priority-search.companies` | lista | Empresas-alvo (Santander, F1RST, Mercado Livre/Pago, Mastercard, Visa, Nubank, Itaú, BTG, Google, Microsoft, Amazon/AWS) |
| `notifications.worker-delay-ms` | `900000` (15 min) | Ciclo de envio de notificações pendentes |
| `notifications.telegram.enabled` | `true` | Liga o Telegram (sem token, usa e-mail se houver ou só registra aviso) |
| `applications.reminder-delay-ms` | `3600000` (1 h) | Ciclo dos lembretes de candidatura |
| `profile.desired-roles` | lista | Cargos-alvo **iniciais** (depois o perfil fica no banco) |
| `profile.desired-technologies` | lista | Tecnologias iniciais do perfil |
| `profile.desired-locations` | lista | Locais preferidos iniciais |
| `profile.negative-keywords` | lista | Termos no título que penalizam −80 (Senior, Staff, Lead, Manager, Estágio...) |
| `profile.non-tech-keywords` | lista | Termos de área não-tech (Vendas, Civil, Obras, Financeiro, Almoxarife, Auditor, Operador, Professor...) |

Também em `application.yml`: banco H2 em `./data/jobhunter` (modo PostgreSQL, `AUTO_SERVER`), Flyway com
`baseline-on-migrate`, upload até 10 MB, cookie de sessão `SameSite=Strict` + `HttpOnly`, actuator com
`health,info,metrics`.

### 5.3 Configurações que ficam no banco (não no YAML)

- **Configurações de vagas** do usuário: tela `/app/#/settings` ou `PUT /api/v1/settings` (seção 9).
- **Perfil** (skills, cargos, locais, pretensão): `/api/v1/profile` (seção 13).
- **Fontes e empresas**: criadas pelo seed e editáveis pela API admin.

---

## 6. Coleta de vagas

### 6.1 Fontes e coletores

| Tipo (`SourceType`) | Coletor | Como funciona | Observações |
|---|---|---|---|
| `LINKEDIN` | `LinkedInCollector` | Endpoint público *guest* de busca (HTML). Pagina até `pages=N` (padrão 5, máx. 10; 10 vagas/página). Busca a descrição de até 12 vagas novas por execução em `/jobs-guest/jobs/api/jobPosting/{id}`, com pausas de 800 ms (página) e 350 ms (detalhe). Cache de 5.000 ids já enriquecidos. Busca que enche todas as páginas na janela completa faz as 3 coletas seguintes na janela das últimas 24 h (mesmas requisições, vagas novas) e depois volta à janela completa. Data de publicação = início do dia informado, no horário de Brasília | Não é API oficial; sujeito a 429 e páginas de verificação; os resultados vêm por relevância (ordenação por data é ignorada) |
| `GUPY` | `GupyCollector` | Página pública `portal.gupy.io/job-search/term=...`, renderizada no servidor; lê o JSON de `__NEXT_DATA__`. 12 vagas/página, `pages=N` (padrão 10, máx. 20; para antes quando a busca acaba). Converte endpoints antigos da API JSON (404) automaticamente | `robots.txt` permite; layout pode mudar. As buscas por nome de empresa (C6, PicPay, XP, BTG, Inter) retornam zero vagas: o termo parece ser comparado só com o **título** da vaga (hipótese, não confirmada) |
| `GREENHOUSE` | `GreenhouseCollector` | API pública `boards-api.greenhouse.io/v1/boards/{empresa}/jobs?content=true` | **Feed completo** da empresa |
| `LEVER` | `LeverCollector` | API pública `api.lever.co/v0/postings/{empresa}?mode=json` | **Feed completo** da empresa (nenhuma fonte ativa hoje) |
| `WORKDAY` | `WorkdayCollector` | `POST .../wday/cxs/{tenant}/{site}/jobs` com `searchText` (configuração da fonte), paginado (20 por página, até 15 páginas = 300 vagas); busca a descrição de cada vaga, com cache de 24 h | Santander, Accenture, Citi, Mastercard |
| `VAGAS_COM` | `VagasComCollector` | HTML da busca do Vagas.com, paginado com `?pagina=N` (40 vagas/página; `pages=N`, padrão 3, máx. 10) | |
| `HTML` | `HtmlCollector` | HTML genérico: filtra links por texto ou `regex:`; `details` busca a descrição e o título (`<h1>`) na página da vaga; `location=X` fixa o local; `title=slug` tira o título do link. O texto inteiro do cartão não é usado como título quando há alternativa | InfoJobs (só a 1ª página: o site não pagina por parâmetro) e oTrainee |
| `JSON_API`, `RSS` | — | Reservados (sem coletor) | |

O seed (`DataSeeder`) cria cerca de **100 fontes** (fontes extras cadastradas pela API também são coletadas),
divididas em:
- **Buscas por cargo:** desenvolvedor júnior, software engineer, SDE, engenheiro de software (I), backend, Java, full stack, QA, analista de sistemas, IA generativa.
- **Objetivo de carreira (DevSecOps):** DevOps/SRE/Cloud e segurança/AppSec — duas buscas combinadas no LinkedIn, seis na Gupy (a já existente devops e as novas sre, cloud, devsecops, segurança da informação e analista de infraestrutura) e duas no Vagas.com.
- **Trainee:** tecnologia e busca ampla.
- **Bancos e fintechs:** Itaú, Bradesco, BTG, C6, Inter, Banco do Brasil, Caixa, Safra, Sicredi, Sicoob, Citi, XP, PicPay, PagBank, Nubank.
- **Empresas com quadro próprio:** QuintoAndar e Gympass (Greenhouse). As fontes "Nubank Greenhouse" (quadro
  vazio) e "CloudWalk Lever" (HTTP 404) deixaram de funcionar e são desativadas pelo seed; o Nubank segue
  coberto pelas buscas do LinkedIn e a CloudWalk está sem fonte dedicada.
- **Busca prioritária** (seção 10).

O seed é idempotente: cria o que falta e atualiza endpoint/configuração de fontes existentes.

### 6.2 Agendamento

- **Despachante** (`CollectionScheduler`), a cada 30 s: coleta as fontes ativas com `next_run_at` vencido,
  **prioritárias primeiro**.
- Cada fonte volta a rodar depois de `polling_interval_seconds` (900 s = 15 min) + **jitter** de 0–90 s.
- **No startup**, antes do fluxo normal, a **varredura prioritária** coleta todas as fontes prioritárias e envia
  os alertas na hora (seção 10).
- As coletas só começam depois do `ApplicationReadyEvent` (fim dos runners de startup).

### 6.3 Resiliência

- **Circuit breaker por fonte:** 5 falhas seguidas → fonte pausada por 30 minutos.
- **`SafeHttpClient`:**
  - timeout de conexão 10 s e de requisição 20 s;
  - até 3 tentativas, com backoff de 5 s e 10 s em 408, 429 e 5xx;
  - resposta limitada a 5 MB;
  - user-agent de navegador para fontes HTML.
- **Execução registrada** em `collection_runs`: sucesso, vagas encontradas, novas, atualizadas e erro.
- **Falha em uma vaga** não interrompe a coleta da fonte: fica registrada no log e a coleta segue.

### 6.4 Pipeline de ingestão (`CollectionService.ingest`)

Para cada vaga coletada:

1. **Empresa:** em agregadores, a empresa vem do anúncio. O nome é canonicalizado ("Santander Brasil",
   "Santander Digital Services" → "Santander") e a empresa é criada se não existir (categoria `DISCOVERED`).
2. **Hashes:**
   - `identityHash = sha256(empresa | título normalizado | local | externalId)`; sem `externalId` (fontes HTML),
     `sha256(empresa | chave do título real | local | link)` — o título normalizado é uma categoria
     ("Software Engineer") e juntava vagas diferentes;
   - `contentHash = sha256(título | descrição | local)`.
3. **Deduplicação** (seção 6.6).
4. **Vaga existente:**
   - atualiza `lastSeenAt` e reabre se estava encerrada (`REPUBLISHED`);
   - completa dados que faltavam (data de publicação, descrição);
   - troca o link do LinkedIn pelo link direto do ATS (sistema de recrutamento da empresa) quando houver;
   - se o **mesmo anúncio** (mesmo `externalId` vindo da mesma fonte ou, sem `externalId`, o mesmo link) alterou
     o conteúdo, guarda a versão anterior (seção 6.7) e reavalia. Outro anúncio de título igual fundido na mesma
     vaga não sobrescreve o conteúdo.
5. **Vaga nova:**
   - normaliza senioridade e modalidade e extrai salário, contrato e benefícios;
   - grava se for recente e de tecnologia suficiente para entrar na base global;
   - roda a personalização dos usuários: pré-filtro barato → score → materialização seletiva em
     `user_job_matches`.
6. **Notificação por usuário** (seção 11) e registro no histórico de avaliações.
7. **Feed completo** (Greenhouse/Lever): vagas da fonte ausentes numa coleta bem-sucedida são encerradas — exceto a
   vaga que foi vista nessa mesma coleta por outro anúncio de título igual fundido nela.

Vagas que falham no pré-filtro de um usuário não são materializadas para ele. A API pode mostrá-las como
`archived=true`, `matchScore=null` e `hiddenReason="Fora das suas configurações"`, sem afetar outros usuários.

### 6.5 Cadastro de novas fontes (sem mudar código)

```powershell
$gupy = (Invoke-RestMethod "http://localhost:8080/api/v1/companies?size=500").content | Where-Object slug -eq "gupy-busca"
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/admin/sources -ContentType "application/json" -Body (@{
  companyId = $gupy.id; name = "Gupy: qa junior"; sourceType = "GUPY"
  endpointUrl = "https://portal.gupy.io/job-search/term=qa%20junior"
} | ConvertTo-Json)
```

Configuração por tipo: LinkedIn `pages=N`; Gupy `pages=N`; Vagas.com `pages=N`; Workday = texto de busca; HTML =
`filtro|details|location=Brasil|title=slug` (filtro de link por substring ou `regex:...`).

### 6.6 Deduplicação

Na ordem:
1. mesma fonte + mesmo `externalId`;
2. mesmo `externalId` em **outra busca do mesmo tipo de fonte**: no LinkedIn, na Gupy e no Vagas.com o id é do
   site, não da busca, então título ou local editados não criam outra vaga. Nos ATS por empresa (Workday,
   Greenhouse, Lever) só vale dentro da mesma empresa;
3. mesmo `identityHash`;
4. **mesmo link**, para vagas sem `externalId` (fontes HTML, onde o título do cartão pode mudar a cada dia);
5. **mesma empresa + mesma chave de título + mesma cidade** (título sem acentos e pontuação). Pega a mesma vaga
   vinda de fontes diferentes (ex.: Workday e LinkedIn), sem juntar vagas iguais em cidades diferentes. Não se
   aplica à "empresa" de um agregador (InfoJobs, oTrainee), onde o mesmo título é de empresas diferentes.

No startup, `DuplicateJobCleanup` remove duplicatas antigas que escaparam dessas regras (mesma empresa + título +
local; mesmo link sem `externalId`; mesmo `externalId` no mesmo site).
Notificações também têm deduplicação entre fontes (seção 11): só a **mesma** vaga (empresa, título real e cidade)
é calada — outra vaga da mesma empresa gera alerta.

### 6.7 Histórico de versões do anúncio

Quando a **fonte de origem** muda título, descrição ou local, a versão anterior vai para
`job_posting_versions`. A vaga é atualizada e reavaliada. Outra fonte com a mesma vaga **não** sobrescreve o
conteúdo, para evitar que um resumo do LinkedIn apague a descrição completa do ATS.
Consulta: `GET /api/v1/jobs/{id}/versions`.

---

## 7. Normalização e extração

### 7.1 Senioridade (`JobNormalizer.detectSeniority`)

Título primeiro, depois a descrição:

| Resultado | Gatilhos |
|---|---|
| `INTERN` | estágio, estagiário(a), intern(ship); **aprendiz/apprentice no título**; "jovem aprendiz" na descrição |
| `TRAINEE` | trainee |
| `SENIOR` | senior/sênior/sr, especialista, staff, principal, lead, manager, gerente, coordenador, diretor, arquiteto; numerais III/IV/V; ≥ 5 anos exigidos na descrição |
| `MID` | pleno, mid-level, PL; numeral II |
| `JUNIOR` | junior/júnior/jr, entry level, associate; numeral I |
| `UNKNOWN` | nada encontrado |

A reavaliação completa reaplica essa detecção às vagas existentes. Assim, regras novas (ex.: Jovem Aprendiz)
também valem para o que já foi coletado.

### 7.2 Modalidade

`REMOTE` (remoto, remote, home office, anywhere) → `HYBRID` (híbrido, hybrid) → `ONSITE` (presencial, on-site)
→ `UNKNOWN`, procurando no local e na descrição. Também existe `FLEXIBLE`. O coletor da Gupy anexa ao local a
modalidade informada pela plataforma ("São Paulo — Híbrido").

### 7.3 Salário, contrato e benefícios

- **`JobInfoExtractor`:** extrai da descrição o texto do salário ("R$ 3.000 a R$ 4.500"), duração de contrato
  e benefícios (VR, plano de saúde, Gympass...).
- **`SalaryParser`:** converte em `salaryMin`/`salaryMax` mensais e identifica o tipo de contrato
  (CLT, PJ, estágio, bolsa).

### 7.4 Catálogo de tecnologias (`TechCatalog`)

Cerca de 80 tecnologias com expressões regulares próprias (Java, Spring Boot, Kotlin, C#, .NET, Python, Go,
TypeScript, Node.js, React, SQL, PostgreSQL, Docker, Kubernetes, Terraform, AWS, Azure, GCP, Linux...).

- **Uso:** detecta menções com o trecho de evidência e canoniza os nomes das skills do perfil.
- **Transferibilidade:** registra relações como Java→Kotlin/C#/.NET e Docker→Kubernetes. Ela é apenas
  **informativa**: não conta como experiência comprovada.

---

## 8. Avaliação de compatibilidade (score)

Versão das regras: **`SCORING_VERSION = 2.1`** (`MatchingService`).

### 8.1 Critérios

Cada critério recebe um valor de 0 a 1, multiplicado pelo peso:

| Critério | Peso | Como é calculado |
|---|---:|---|
| Compatibilidade técnica | 30 | Tecnologias da vaga × skills do perfil, ponderadas pelo domínio (`EXPERIENCED` 1.0, `FAMILIAR` 0.6, `LEARNING` 0.3). `0,5 × proporção atendida + 0,5 × cobertura (até 4 skills)`. Sem tecnologia identificada: 0,5 (descrição curta, com incerteza) ou 0,4 |
| Alinhamento de carreira | 25 | Alinhamento da trilha (8.3) + bônus de sinais DevSecOps (até +0,2; segurança vale o dobro). Trainee com sinal de tecnologia: mínimo 0,75. **Vaga operacional: metade** |
| Senioridade | 15 | Júnior/Trainee 1,0 · Pleno `0,4 + 0,4 × técnica` (com risco) · Não informada 0,6 (incerteza) · demais 0. Exige 3+ anos: ×0,6 |
| Remuneração e benefícios | 15 | Salário divulgado × pretensão do perfil (1,0 se ≥ pretensão; senão proporcional, a partir de 0,4). Divulgado sem pretensão: 0,8. Citado sem valor: 0,6. **Não informado: 0,4 + incerteza.** Benefícios: +0,1 |
| Empresa e crescimento | 10 | Prioridade 1: 1,0 · prioridade 2: 0,8 · banco/fintech/big tech: 0,7 · outras: 0,4 |
| Modelo de trabalho e local | 5 | Remoto 1,0; híbrido na região preferida 1,0; presencial 0,85; exterior conforme `acceptInternational` |

### 8.2 Penalidades (aplicadas sobre a soma)

| Situação | Penalidade |
|---|---:|
| Termo negativo no título (Senior, Staff, Lead, Manager, Estágio...) | −80 |
| Área não-tech no título e o próprio título não define trilha de tecnologia | −70 e trilha fora de tecnologia |
| Termo não-tech no título, mas o título define trilha de tecnologia | −15 |
| Senioridade SENIOR | −80 |
| STAFF / PRINCIPAL / INTERN | −100 |

O score final fica entre 0 e 100. Uma vaga afirmativa **não** perde pontos: o score mede só
compatibilidade. Quem decide se ela aparece são as suas configurações (seção 9); o grupo é informado em `risks`.

Na versão 2.1, termos não-tech no **título** têm prioridade sobre menções acidentais na descrição. Exemplo:
"Engenheiro Civil de Obras Trainee" vira fora de tecnologia mesmo que a descrição cite software ou Excel. Se o
título já define uma trilha técnica ("Desenvolvedor Java - Time Comercial"), aplica só a penalidade leve de −15.

### 8.3 Trilhas (`CareerTrack`) e alinhamento DevSecOps

| Trilha | Alinhamento |
|---|---:|
| DevSecOps | 100% |
| Application/Cloud Security | 95% |
| SRE · Platform Engineering · DevOps | 90% |
| Cloud | 85% |
| Infraestrutura · Backend | 70% |
| Software Engineering | 65% |
| Programa de entrada em tecnologia | 60% |
| QA / Testes | 45% |
| Dados / IA | 40% |
| Não identificada | 40% |
| Outra área de tecnologia | 35% |
| Fora de tecnologia | 0% |

A trilha vem do título (`CareerClassifier`). Se o título for genérico ("Programa de Trainee 2026"), vem da trilha
mais citada na descrição, com incerteza registrada.
**Score DevSecOps (0–100)** = alinhamento da trilha + bônus de sinais, reduzido à metade se a vaga for operacional.

Sinais DevSecOps procurados no texto:
- CI/CD;
- infraestrutura como código (Terraform, Ansible...);
- containers e Kubernetes;
- observabilidade (Prometheus, Grafana, SLO...);
- cloud;
- segurança (OWASP, SAST/DAST, IAM, hardening, pentest...).

### 8.4 Engenharia × operacional (`OpportunityType`)

- **Sinais operacionais:**
  - suporte N1/N2;
  - N3, NOC, support/help desk/service desk no título;
  - help desk e service desk;
  - atendimento a usuários e chamados/tickets;
  - plantão e escala 12x36 ou 24x7;
  - rotinas operacionais;
  - manutenção de equipamentos.
- **Sinais de engenharia:**
  - desenvolvimento e automação;
  - arquitetura;
  - IaC e pipelines CI/CD;
  - observabilidade;
  - APIs e microsserviços;
  - boas práticas (code review, testes, TDD).

Cargo de suporte/atendimento no título adiciona o sinal **"Cargo de suporte/atendimento"** e torna a vaga
`OPERATIONAL`, salvo quando sinais de engenharia dominam a descrição. A regra não é aplicada a títulos claros de
DevSecOps, AppSec, SRE, Platform ou DevOps.

Resultado: `ENGINEERING`, `OPERATIONAL`, `MIXED` ou `UNKNOWN`.

### 8.5 Classificação

| Score | Rótulo |
|---|---|
| 90–100 | Excelente oportunidade |
| 75–89 | Alta prioridade |
| 60–74 | Boa oportunidade |
| 40–59 | Oportunidade secundária |
| < 40 | Baixa compatibilidade |

> A especificação original usa outras faixas (90/80/70/60). O código usa as faixas acima.

### 8.6 Resultado completo (`MatchResult`)

`score`, `classification`, `summary`, `criteria[]` (chave, rótulo, peso, valor, pontos, detalhe, evidências),
`matchedSkills`, `missingSkills`, `transferableSkills`, `detectedTechnologies`, `positives`, `risks`,
`uncertainties`, `penalties`, `careerTrack`, `careerTrackLabel`, `opportunityType`, `devsecopsScore`.
Disponível em `GET /api/v1/jobs/{id}/evaluation` (sempre com o perfil atual).

### 8.7 Histórico e reavaliação

- Cada resultado diferente é gravado em `job_matches` por usuário: versão do perfil, versão das regras, totais e
  o JSON completo, com hash para não duplicar.
- O estado corrente por usuário fica materializado em `user_job_matches`: score, `devsecopsScore`, visibilidade,
  motivo de ocultação, urgência, versão do perfil, versão das configurações e versão do scoring.
- **Reavaliação completa** (`JobEvaluationService.reevaluateAll`):
  - roda no startup, quando o perfil muda e quando as configurações mudam;
  - reaplica senioridade, score, trilha, salário, urgência e visibilidade;
  - **não gera notificações retroativas**;
  - pedidos simultâneos são enfileirados, nunca executados em paralelo.

---

## 9. Configurações de vagas (filtros do usuário)

Tela: **`/app/#/settings`**. API: `/api/v1/settings`. Guardadas por usuário em `user_settings`.
Score/visibilidade ficam em `user_job_matches`; favorito, descarte, abertura, notificação e clique no link oficial
ficam em `user_job_states`.

### 9.1 O que pode ser configurado

| Configuração | Opções | Padrão inicial |
|---|---|---|
| Níveis | Estágio/Aprendiz, Trainee, Júnior, Pleno, Sênior, Staff, Principal | Trainee, Júnior |
| Incluir vagas sem nível informado | sim/não | sim |
| Modalidades | Remoto, Híbrido, Presencial | as três |
| Cidades para híbrido/presencial | lista livre | São Paulo |
| Incluir região metropolitana de SP | sim/não | sim |
| Vagas remotas | Só no Brasil / Qualquer país | Só no Brasil |
| Incluir vagas sem modalidade informada | sim/não | sim |
| Vagas afirmativas: "faço parte de" | Pessoas negras (pretas e pardas), Mulheres, PCD, LGBTQIA+, Pessoas trans, Indígenas, 50+, Refugiadas, Neurodivergentes | novos usuários: nenhum; OWNER: Pessoas negras + consentimento |
| Áreas | as 15 trilhas da seção 8.3 | todas, exceto "Fora de tecnologia" |
| Esconder vagas operacionais | sim/não | não |
| Score mínimo | 0–100 | 60 |
| Termos que escondem a vaga (no título) | lista livre | — |
| Empresas que nunca devem aparecer | lista livre | — |
| Telegram | `telegramChatId`, notificações ligadas/desligadas | OWNER pode cair no `TELEGRAM_CHAT_ID` do `.env` |
| Resumo diário | `digestEnabled`, `digestHour` (0–23) | desligado, 8h |

### 9.2 Como cada regra decide (`JobPreferenceFilter`)

Cada regra violada gera um motivo legível. Para cada usuário, o motivo fica em `user_job_matches.hidden_reason`.

| Regra | Esconde quando | Exemplo de motivo |
|---|---|---|
| `SCORE` | score < mínimo | "Score 45 abaixo do mínimo 60" |
| `SENIORITY` | nível não selecionado (ou sem nível com a opção desligada) | "Nível Pleno não selecionado" |
| `WORK_MODE` | modalidade desmarcada | "Presencial (modalidade não selecionada)" |
| `LOCATION` | ver abaixo | "Híbrida em Rio de Janeiro, RJ (fora das cidades escolhidas)" |
| `AFFIRMATIVE` | vaga exclusiva para grupo do qual você não faz parte | "Vaga afirmativa para Pessoas com deficiência (PCD)" |
| `AREA` | trilha não selecionada | "Área Dados / IA não selecionada" |
| `OPERATIONAL` | operacional com a opção ligada | "Vaga operacional (suporte/chamados)" |
| `KEYWORD` | termo excluído no título (palavra inteira, sem acento) | "Título contém \"php\"" |
| `COMPANY` | empresa excluída | "Empresa XPTO excluída" |

**Local e modalidade:**
- **Remota:** passa se "Remoto" estiver marcado. Com "Só no Brasil", vagas remotas no exterior ficam ocultas.
- **Híbrida/presencial:** a modalidade precisa estar marcada; vaga no exterior fica oculta; a **cidade** (primeiro
  trecho do local) precisa estar na lista. "São Paulo" com a região metropolitana marcada também aceita Barueri,
  Alphaville, Osasco, Santana de Parnaíba, Carapicuíba, Cotia, Taboão da Serra, Embu, Jandira, Itapevi, ABC,
  Diadema, Mauá, Guarulhos, Arujá, Itaquaquecetuba, Poá, Suzano, Mogi das Cruzes, Ferraz, Franco da Rocha,
  Caieiras, Cajamar e Mairiporã. Campinas, por exemplo, não entra.
- **Sem modalidade:** se a opção estiver ligada, o local ainda é verificado. Passam "Remoto", "Brasil" sem cidade e
  as cidades escolhidas; ficam ocultas as outras cidades e o exterior.
- Locais genéricos ("Brasil", "2 Locations") não reprovam a vaga: o local fica como incerto.

**Vagas afirmativas:**
- Os grupos de elegibilidade são dado sensível. Salvar `eligibleGroups` exige `sensitiveDataConsent: true`, que
  grava `sensitive_consent_at`. Revogar o consentimento apaga os grupos.
- Vagas abertas a todos **sempre** aparecem.
- A detecção vem do `AffirmativeActionFilter`:
  - o título é lido inteiro;
  - na descrição, só contam frases de exclusividade sobre **esta vaga** ("vaga exclusiva/afirmativa para...",
    "processo seletivo destinado a...").
- Não tornam a vaga exclusiva:
  - frases genéricas de diversidade;
  - "também destinadas a PcD", "preferencialmente", "exclusivas ou não";
  - benefícios ("auxílio destinado a pais de filhos com deficiência");
  - declarações gerais da empresa ("contamos com oportunidades afirmativas para...").
- **Elegibilidade:**
  - **"Mulheres" combinado com outro grupo exige os dois** ("mulheres negras" exige marcar Mulheres e Pessoas negras);
  - nas demais combinações **basta um** ("pessoas negras e pessoas com deficiência").

**Sempre visíveis para aquele usuário:** favoritas e vagas com candidatura, mesmo fora das regras.

### 9.3 Efeito de salvar

1. A versão das configurações é incrementada e o salvamento vai para a auditoria.
2. Depois do commit, as vagas daquele usuário são reavaliadas: as que deixam de cumprir as regras ficam ocultas,
   e as que passam a cumprir voltam.
3. Vagas ocultas para o usuário não são notificadas nem entram em URGÊNCIA para ele.
4. Na coleta, a vaga global pode ser gravada uma vez e materializada só para usuários cujo pré-filtro passa.
   Para os demais, a API sinaliza "Fora das suas configurações" sem criar estado de match.

### 9.4 Prévia

`POST /api/v1/settings/preview` simula as regras propostas sobre as vagas já guardadas (sem as descartadas).
Retorna:
- totais: avaliadas, visíveis hoje, visíveis com as novas regras e ocultas;
- quantas vagas cada regra esconde;
- até 8 exemplos de vagas que deixariam de aparecer.

Nada é gravado. A tela recalcula a prévia 0,5 s depois de cada mudança.

---

## 10. Busca prioritária e alertas de URGÊNCIA

**No startup**, antes do fluxo normal, todas as fontes marcadas como prioritárias são coletadas e os alertas
saem na hora. Fontes prioritárias:
- uma busca no LinkedIn (Brasil, 30 dias) por **empresa-alvo + cargos de entrada** para cada empresa:
  Santander/F1RST, Mercado Livre/Pago, Mastercard, Visa, Nubank, Itaú, BTG, Google, Microsoft e Amazon/AWS;
- a Workday da Mastercard;
- o Greenhouse do Nubank e as Workday do Santander;
- as buscas de trainee da Gupy (Itaú, BTG, Santander, Nubank);
- a busca de trainee do Itaú no LinkedIn;
- as buscas de SDE e Software Engineer I.

Uma vaga, de qualquer fonte e a qualquer momento, é **urgente** quando, ao mesmo tempo:
1. é de uma **empresa-alvo** (`priority-search.companies`);
2. tem **cargo de entrada**: Trainee, Graduate, Early Career, New Grad, SDE I, Engineer I, Engenheiro(a) de X I,
   Analista/Engenheiro/Desenvolvedor Júnior. Ficam de fora estágio, aprendiz, sênior/pleno/lead/manager e
   níveis II/III/IV;
3. é **de tecnologia**: sinal no título; ou título genérico com ao menos 2 tecnologias do perfil na descrição;
   ou programa genérico com trilha de tecnologia/dados na descrição;
4. tem **score ≥ 60**;
5. está **visível** pelas configurações do usuário.

O alerta começa com **🚨🚨 URGÊNCIA 🚨🚨**. No painel, o card ganha borda vermelha e vai para o topo.

---

## 11. Notificações

- **Outbox por usuário:** a coleta enfileira em `notifications` com `user_id`, `channel`, `kind` e `dedupe_key`;
  o `NotificationWorker` envia a cada 15 min, e a varredura prioritária envia na hora.
- **Canais:** `TELEGRAM` e `EMAIL`. Telegram usa `user_settings.telegram_chat_id`; o OWNER usa `TELEGRAM_CHAT_ID`
  como fallback. E-mail usa `MailService`, ligado só quando `MAIL_HOST` está configurado.
- **Tipos (`kind`):** `NEW`, `URGENT` e `DIGEST`.
- **Alertas instantâneos e URGÊNCIA:** continuam **só por Telegram**.
- **Deduplicação:** `dedupe_key` único por usuário + canal + vaga; no resumo diário, por usuário + canal +
  `"digest"` + data.
- **Retry:** 5 tentativas com backoff de 30 s, 2 min, 10 min e 1 h, por canal; depois disso, `FAILED`.
- **Regras para notificar uma vaga:**
  - ela está visível pelas configurações daquele usuário e não foi descartada por ele;
  - score ≥ `matching.minimum-notification-score` (60);
  - foi publicada nos últimos **14 dias** (30 para urgentes), quando a data é conhecida;
  - a mesma vaga — mesma empresa, mesmo título real (sem acentos nem pontuação) e mesma cidade — ainda **não** foi
    notificada ao mesmo usuário por outra fonte; outra vaga da mesma empresa gera alerta próprio;
  - ela nunca foi notificada antes para aquele usuário.
- **Conteúdo:**
  - empresa, cargo e score;
  - nível, local e data de publicação;
  - modalidade, salário, contrato e benefícios;
  - até 6 motivos do score;
  - link de candidatura.
- **Resumo diário (`DigestService`):**
  - cron a cada hora no minuto 2, zona `America/Sao_Paulo`;
  - para usuários com `digestEnabled=true` e `digestHour` igual à hora atual;
  - no máximo uma vez por dia;
  - top 5 vagas abertas, visíveis, coletadas desde o último digest (máx. 24 h) e ainda não abertas pelo usuário;
  - mensagem com link `{APP_BASE_URL}/app/#/radar`;
  - canal: Telegram se o usuário tiver chat configurado; senão e-mail se SMTP estiver ligado; senão nenhum;
  - e-mail com assunto **"Seu radar de vagas de hoje — HeadHunter AI"**;
  - funciona mesmo com alertas instantâneos desligados, desde que exista canal para digest.
- **Lembretes de candidatura:**
  - mensagem "⏰ Lembrete" quando a próxima etapa está a menos de 24 h;
  - enviado uma vez por agendamento (reagendar a etapa libera um novo lembrete);
  - só para candidaturas ativas.
- **Sem canal,** a notificação não é enviada e o log registra o motivo.

---

## 12. Retenção, arquivamento e encerramento

| Mecanismo | Quando | O que faz |
|---|---|---|
| **Remoção por idade** | startup + 24 h | Remove vagas publicadas (ou vistas pela 1ª vez) há mais de 30 dias, exceto favoritas ou com candidatura de qualquer usuário. Limpa notificações, avaliações e versões órfãs |
| **Ocultação (arquivamento)** | toda avaliação | Vaga fora das configurações de um usuário fica `archived` para ele, com `hiddenReason`; volta se as regras mudarem |
| **Descarte manual** | botão 🗑 ou API | `discarded` em `user_job_states`: some das listagens daquele usuário; restaurável |
| **Encerramento por feed** | cada coleta Greenhouse/Lever | Vaga ausente do quadro da empresa → `CLOSED` (feed vazio é ignorado) |
| **Encerramento por inatividade** | a cada 6 h | Vaga não vista há 21 dias → `CLOSED` |
| **Reabertura** | coleta | Vaga encerrada que reaparece → `REPUBLISHED` |

Status de vaga: `OPEN`, `CLOSED`, `REPUBLISHED`. Vagas encerradas continuam visíveis, marcadas com a tag
"⛔ Encerrada".

---

## 13. Perfil do candidato e currículo

- **Tela React:** `/app/#/profile`.
- **Perfil por usuário** (`candidate_profiles`):
  - dados gerais: nome, headline, resumo, objetivo de carreira, cargos-alvo e locais;
  - preferências: modalidades aceitas, pretensão mínima, aceitar exterior e idiomas;
  - `version`: cada mudança relevante a incrementa e dispara a reavaliação das vagas.
- **Seed inicial** (`ProfileSeeder`, só no primeiro start):
  - skills declaradas como `EXPERIENCED`: Java, Spring, REST, TypeScript, Node.js, React, Selenium/Cucumber/Appium,
    Linux, Windows Server, GitHub Actions, CI/CD, Docker, GHCR, VPN, Networking, SQL, PostgreSQL;
  - demais tecnologias do YAML como `FAMILIAR`.
- **Skills:** nível (`EXPERIENCED`/`FAMILIAR`/`LEARNING`), anos, origem (`MANUAL`, `RESUME`, `LINKEDIN`, `SEED`) e
  evidência.
- **Experiências:** empresa, cargo, início/fim, atual e descrição.
- **Currículo:**
  - importa **PDF** (PDFBox), **DOCX** (leitura de `word/document.xml`, com proteção contra zip bomb de 20 MB)
    ou **TXT/MD**, até 10 MB;
  - guarda só o **texto extraído** (até 200 mil caracteres), não o arquivo;
  - sugere tecnologias detectadas, com trecho de evidência, **sem alterar o perfil**;
  - a tela exige confirmação explícita antes de adicionar as skills; o nível padrão sugerido é **Familiar**;
  - PDF escaneado (imagem) ou protegido por senha não é suportado;
  - o currículo pode ser excluído (LGPD).

---

## 14. Candidaturas (Kanban)

O sistema **apenas registra** o que você fez; nunca envia candidaturas.

**Etapas** (`ApplicationStatus`, nesta ordem):
1. Vaga salva
2. Planejando candidatura
3. Candidatura enviada
4. Em análise
5. Contato com recrutador
6. Entrevista RH
7. Entrevista técnica
8. Teste técnico
9. Entrevista final
10. Proposta recebida
11. Aprovado
12. Reprovado
13. Desistência

- **Criação:**
  - a partir de uma vaga coletada (idempotente: a mesma vaga devolve a mesma candidatura) ou manual;
  - ao criar, a vaga deixa de ficar oculta ou descartada para aquele usuário.
- **Campos:** recrutador, contato, próxima etapa e data, pretensão, salário negociado, data de envio, notas,
  feedback.
- **Data de envio:** preenchida automaticamente na primeira mudança para "enviada" ou etapa posterior
  (exceto desistência).
- **Linha do tempo** (`application_events`): criação, mudança de etapa (de → para, com nota), notas, feedback e
  lembretes.
- **Lembretes:** seção 11.
- **Interface:**
  - no painel clássico, o botão 📋 registra a vaga como "Vaga salva";
  - no React, a tela `/app/#/applications` exibe o Kanban com colunas por etapa, drag-and-drop e um `<select>`
    acessível de status em cada card;
  - há criação manual (empresa, cargo, link e etapa inicial) e opção para mostrar/ocultar colunas encerradas vazias;
  - o painel lateral edita próxima etapa e data/hora (base do lembrete no Telegram), recrutador/contato,
    pretensão, salário negociado, notas e feedback;
  - a linha do tempo mostra eventos e permite adicionar interação como nota;
  - a candidatura pode ser excluída pelo painel lateral.

---

## 15. Interfaces web

### 15.1 Painel clássico (`/`)

- **Vagas dos últimos N dias**, métricas de qualidade e administração, com urgentes primeiro.
- **Filtros no navegador:** score mínimo, nível, modalidade, país, empresa (com contagens), só com salário,
  só favoritas e busca textual.
- **Contadores:** vagas visíveis, novas em 24 h, score ≥ 80, candidaturas ativas, em entrevista e notificações.
- **Métricas:** link **"📊 Qualidade"** para os indicadores de feedback.
- **Card da vaga:**
  - empresa, cargo, score e tags (🚨 URGÊNCIA, ⛔ Encerrada, 🛡 DevSecOps, nível, modalidade, local, país);
  - salário, contrato, benefícios e datas;
  - ações: candidatar-se, 📋 Kanban, 🗑 descartar, ⭐ favoritar, 👍 relevante e 👎 irrelevante.
- **Links** para Configurações, Qualidade, administração e app React.

### 15.2 App React (`/app`)

- **Públicas:** `#/login`, `#/register`, `#/forgot-password`, `#/reset-password`, `#/terms`, `#/privacy`.
  Termos e privacidade descrevem o tratamento real: dados coletados, bases legais (LGPD art. 7º V, 11 I e
  7º IX), compartilhamento apenas com Telegram e provedor de e-mail, retenção, direitos do titular, canal para
  exercê-los e medidas de segurança. São template inicial e precisam de revisão jurídica antes de abertura pública.
- **Shell autenticado:** cabeçalho com Radar, Vagas, Candidaturas, Perfil, Configurações, usuário logado
  (link para **Minha conta**), **Sair** e link para **Painel clássico** (`/`).
- **Radar** (`#/radar`): top 10 por score do usuário, janelas `COLLECTED_TODAY`, `PUBLISHED_TODAY` e `WEEK`,
  opção "ocultar já abertas".
- **Vagas** (`#/jobs`): abas Visíveis, Ocultas pelas regras e Descartadas; busca, ordenação por compatibilidade,
  coleta ou publicação; paginação.
- **Detalhe** (`#/jobs/:id`): "Por que esta vaga é recomendada?", critérios com barras e evidências, skills
  atendidas/ausentes/transferíveis, positivos, riscos, incertezas, penalidades, descrição original e ações
  (link oficial, registrar candidatura, favoritar, descartar, 👍/👎 com motivo).
- **Candidaturas** (`#/applications`): Kanban com drag-and-drop, seletor acessível de etapa, painel lateral de
  edição/detalhe, linha do tempo, notas de interação, criação manual e exclusão.
- **Perfil** (`#/profile`): dados gerais, objetivo, cargos/locais/idiomas, pretensão, upload de currículo,
  confirmação das tecnologias detectadas, skills com nível e experiências.
- **Configurações** (`#/settings`):
  - seções Nível, Modalidade e local, Vagas afirmativas, Áreas (agrupadas em "Rumo a DevSecOps", "Engenharia"
    e "Outras"), Score e exclusões, consentimento LGPD, Telegram, notificações e resumo diário;
  - rodapé fixo com a prévia ao vivo ("Com estas regras: X de Y vagas visíveis (hoje Z)") e a contagem por regra;
  - ações: Restaurar padrão, Desfazer e Salvar;
  - validação no cliente e no servidor.
- **Minha conta** (`#/account`): criar/trocar senha, baixar dados em JSON e excluir conta (desabilitado para o
  OWNER). A tela é aberta ao clicar no nome do usuário no cabeçalho.
- **Aceite de termos:** cadastro exige checkbox obrigatório com links para termos/privacidade. Após cadastro, o
  usuário vai para `#/profile`. Usuários logados sem aceite da versão atual veem o bloqueio "Antes de continuar"
  com "Li e aceito" ou "Sair".
- **Login** (`#/login`): mostra mensagem específica após exclusão da conta (`#/login?deleted`).
- **Componentes reutilizáveis:** `Card`, `CheckboxCard`, `Toggle` (`role="switch"`), `TagInput` (Enter/vírgula
  adiciona, Backspace remove) e `Button`.
- **Sessão expirada:** redireciona para `#/login`. Após o login, volta para a página pedida.

---

## 16. API REST

Base: `http://localhost:8080`. Rotas públicas: `/app/**`, `/login`, `/api/v1/auth/**`, OAuth2 e
`/actuator/health`. As demais exigem sessão ou HTTP Basic. API sem sessão responde 401 JSON; navegador é
redirecionado para `/app/#/login`. Erros seguem o padrão **ProblemDetail** (`title`, `detail`, `status`):
- 400: validação, JSON inválido, enum desconhecido ou parâmetro ausente;
- 401/403: não autenticado ou sem papel exigido;
- 404: recurso não encontrado;
- 413: upload acima de 10 MB.

### 16.1 Autenticação e conta

| Método | Rota | Descrição |
|---|---|---|
| POST | `/login` | Login por formulário (`username`, `password`); retorna JSON quando `Accept: application/json` ou `X-Requested-With` |
| POST | `/logout` | Logout; 204 quando a chamada pede JSON |
| GET | `/api/v1/auth/providers` | Provedores habilitados, `termsVersion`, `operatorName` e `contactEmail` |
| GET | `/api/v1/auth/csrf` | Emite/lê cookie `XSRF-TOKEN` para enviar no header `X-XSRF-TOKEN` |
| POST | `/api/v1/auth/register` | Cadastro por e-mail/senha; pode exigir `inviteCode`; exige `acceptTerms: true` |
| POST | `/api/v1/auth/password/forgot` | Solicita redefinição; link por e-mail se SMTP estiver ligado ou log se `AUTH_LOG_RESET_LINKS=true` |
| POST | `/api/v1/auth/password/reset` | Redefine com token |
| GET | `/api/v1/me` | Usuário autenticado |
| POST | `/api/v1/me/password` | Troca senha |
| POST | `/api/v1/me/terms` | Aceita versão atual de termos/privacidade |
| GET | `/api/v1/me/export` | Baixa JSON da conta (`Content-Disposition: attachment`) |
| DELETE | `/api/v1/me` | Exclui a conta e encerra a sessão; OWNER não pode excluir a si mesmo |

Versão atual dos termos: **`2026-10`** (`AppUser.CURRENT_TERMS_VERSION`). Ao mudar os textos, altere essa
constante: usuários que não são OWNER precisam aceitar de novo. `GET /api/v1/me` retorna `termsAccepted`,
`termsVersion` e `termsAcceptedAt`; `POST /api/v1/me/terms {"version":"2026-10"}` aceita só a versão atual
(versão antiga retorna 400). O OWNER é isento do bloqueio de aceite.

`GET /api/v1/me/export` gera `headhunter-meus-dados-<data>.json` e registra auditoria `ACCOUNT_EXPORTED`.
O JSON inclui conta (sem `password_hash` nem `google_subject`, só flags `has_password`/`google_linked`),
`terms_version`/`terms_accepted_at`, configurações, perfil, skills, experiências, currículos com texto extraído,
candidaturas e eventos, feedback, estados de vaga com título, avaliações atuais por usuário e notificações.

`DELETE /api/v1/me` recebe:

```json
{ "confirmEmail": "usuario@example.com", "password": "senha-atual" }
```

Exige digitar o e-mail da conta e, se a conta tiver senha, a senha atual. Apaga dados pessoais da conta
(`application_events`, `applications`, `skills`, `work_experiences`, `resumes`, `candidate_profiles`,
`job_matches`, `notifications`, `user_feedback`, `user_job_matches`, `user_job_states`,
`password_reset_tokens`, `user_settings`, `app_users`), limpa o e-mail nos detalhes de auditoria daquele usuário,
registra `ACCOUNT_DELETED` só com o id e invalida a sessão. Outras sessões ainda abertas daquele e-mail passam a
receber 401 até novo cadastro. Vagas globais não são apagadas.

### 16.2 Vagas

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/jobs?visibility=VISIBLE\|ARCHIVED\|DISCARDED\|ALL` | Todas (paginado: `page`, `size`, `sort`) |
| GET | `/api/v1/jobs/recent?days=7&visibility=...` | Vistas nos últimos N dias (1–90) |
| GET | `/api/v1/jobs/search?q=java` | Busca no título/local (só visíveis) |
| GET | `/api/v1/jobs/radar?window=COLLECTED_TODAY\|PUBLISHED_TODAY\|WEEK&limit=10&unseenOnly=false` | Melhores vagas abertas e visíveis para o usuário |
| GET | `/api/v1/jobs/{id}` | Detalhe |
| GET | `/api/v1/jobs/{id}/detail` | Detalhe completo para o React: vaga, descrição, avaliação e rótulo de feedback |
| GET | `/api/v1/jobs/{id}/evaluation` | Avaliação atual completa (`MatchResult`) |
| GET | `/api/v1/jobs/{id}/matches` | Histórico de avaliações |
| GET | `/api/v1/jobs/{id}/versions` | Versões anteriores do anúncio |
| POST | `/api/v1/jobs/{id}/seen` | Marca como aberta pelo usuário |
| POST | `/api/v1/jobs/{id}/apply-click` | Registra clique no link oficial da candidatura |
| POST / DELETE | `/api/v1/jobs/{id}/favorite` | Favoritar / desfavoritar |
| POST / DELETE | `/api/v1/jobs/{id}/discard` | Descartar / restaurar |

Campos de `JobResponse`:
- **Identificação:** `id`, `company`, `title`.
- **Classificação:** `seniority`, `location`, `workMode`, `matchScore`, `devsecopsScore`, `careerTrack`,
  `opportunityType`.
- **Remuneração:** `salaryInfo`, `salaryMin`, `salaryMax`, `contractType`, `contractInfo`, `benefits`.
- **Links:** `applyUrl`, `sourceUrl`.
- **Estado por usuário:** `status`, `favorite`, `urgent`, `archived`, `discarded`, `hiddenReason`.
- **Datas:** `firstSeenAt`, `lastSeenAt`, `publishedAt`, `closedAt`, `seenAt`, `applyClickedAt`.

### 16.3 Feedback e qualidade

| Método | Rota | Descrição |
|---|---|---|
| PUT | `/api/v1/jobs/{id}/feedback` | Rotula como `RELEVANT` ou `IRRELEVANT` com `reason` e `freeText` opcionais |
| DELETE | `/api/v1/jobs/{id}/feedback` | Remove o rótulo do usuário |
| GET | `/api/v1/feedback` | Lista rótulos do usuário |
| GET | `/api/v1/feedback/labels?jobIds=a,b` | Rótulos por vaga (até 500 ids) |
| GET | `/api/v1/feedback/reasons` | Motivos aceitos pela UI |
| GET | `/api/v1/feedback/quality` | Precision@5/10/20, acurácia par a par, rejeições por motivo e falsos positivos/negativos |

Corpo de feedback:

```json
{ "label": "RELEVANT", "reason": "GOOD_MATCH", "freeText": "Boa trilha DevSecOps" }
```

O rótulo guarda um retrato de score, visibilidade, versões de perfil/configuração e `scoringVersion` no momento
da marcação. Ele não altera a visibilidade.

### 16.4 Configurações

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/settings` | Configurações do usuário (`preferences`, `version`, `updatedAt`) |
| PUT | `/api/v1/settings` | Salva e reavalia as vagas |
| POST | `/api/v1/settings/preview` | Simula sem gravar |
| GET | `/api/v1/settings/options` | Opções, rótulos e padrões para montar a tela |

Corpo de `PUT /api/v1/settings`:

```json
{
  "seniorities": ["TRAINEE", "JUNIOR"],
  "includeUnknownSeniority": true,
  "workModes": ["REMOTE", "HYBRID", "ONSITE"],
  "includeUnknownWorkMode": true,
  "onsiteLocations": ["São Paulo"],
  "includeMetroRegion": true,
  "remoteScope": "BRAZIL",
  "eligibleGroups": ["BLACK_BROWN"],
  "tracks": ["DEVSECOPS","APPSEC","SRE","PLATFORM","DEVOPS","CLOUD","INFRASTRUCTURE","BACKEND",
             "QA","DATA","SOFTWARE","TECH_PROGRAM","OTHER_TECH","UNKNOWN"],
  "hideOperational": false,
  "minScore": 60,
  "excludedKeywords": [],
  "excludedCompanies": [],
  "sensitiveDataConsent": true,
  "telegramChatId": "123456789",
  "notificationsEnabled": true,
  "digestEnabled": true,
  "digestHour": 8
}
```

Validação:
- ao menos uma modalidade e uma área;
- ao menos um nível, ou "sem nível" ligado;
- `eligibleGroups` não vazio exige `sensitiveDataConsent: true`;
- `minScore` entre 0 e 100;
- `digestHour` entre 0 e 23;
- até 30 cidades e até 100 termos/empresas;
- valores de enum desconhecidos geram 400.

### 16.5 Perfil e currículo

| Método | Rota | Descrição |
|---|---|---|
| GET / PUT | `/api/v1/profile` | Ler / atualizar o perfil |
| POST | `/api/v1/profile/skills` | Adicionar skill (`name`, `proficiency`, `yearsExperience`, `evidence`) |
| POST | `/api/v1/profile/skills/bulk` | Adicionar várias (`names[]`, `proficiency`, `source`) |
| PUT / DELETE | `/api/v1/profile/skills/{id}` | Editar / remover |
| POST / PUT / DELETE | `/api/v1/profile/experiences[/{id}]` | Experiências |
| POST | `/api/v1/profile/resumes` (multipart `file`) | Importar currículo |
| GET / DELETE | `/api/v1/profile/resumes/{id}` | Texto extraído / excluir |
| POST | `/api/v1/profile/reevaluate` | Reavaliar todas as vagas agora |

### 16.6 Candidaturas

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/applications` | Lista (mais recentes primeiro) |
| GET | `/api/v1/applications/board` | Colunas do Kanban (13 etapas, inclusive vazias) |
| GET | `/api/v1/applications/statuses` | Etapas com rótulo, se é entrevista e se é ativa |
| POST | `/api/v1/applications` | Candidatura manual (`companyName`, `jobTitle`, `applyUrl`, `status`, `notes`) |
| POST | `/api/v1/applications/from-job/{jobId}` | Da vaga coletada (201 nova; 200 se já existia) |
| GET | `/api/v1/applications/by-job/{jobId}` | Candidatura de uma vaga (404 se não houver) |
| GET / PUT / DELETE | `/api/v1/applications/{id}` | Detalhe / editar campos / excluir |
| POST | `/api/v1/applications/{id}/status` | Mover (`{"status":"APPLIED","note":"..."}`) |
| POST | `/api/v1/applications/{id}/notes` | Nota (`{"text":"..."}`) |
| GET | `/api/v1/applications/{id}/events` | Linha do tempo |

### 16.7 Administração e observabilidade

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/companies` | Empresas (paginado) |
| POST | `/api/v1/admin/companies` | Cadastrar empresa |
| GET / POST | `/api/v1/admin/sources` | Listar / cadastrar fontes |
| POST | `/api/v1/admin/sources/{id}/collect` | Coletar agora |
| GET | `/api/v1/admin/sources/{id}/runs` | Execuções da fonte |
| GET / POST | `/api/v1/admin/jobs/purge` | Prévia / executar a limpeza por idade |
| GET | `/api/v1/stats` | Contadores (ver abaixo) |
| GET | `/actuator/health`, `/actuator/info`, `/actuator/metrics` | Saúde e métricas |

`/api/v1/stats` retorna:
- **Vagas por usuário:** `totalJobs` (visíveis), `newLast24h`, `highCompatibility` (score ≥ 80), `openJobs`, `closedJobs`,
  `archivedJobs`, `discardedJobs`.
- **Candidaturas:** `applicationsActive`, `applicationsSent`, `interviewsInProgress`.
- **Notificações:** `notificationsDelivered`, `notificationsPending`, `notificationsFailed`.

### 16.8 Exemplos (PowerShell)

```powershell
$c = Get-Credential   # ADMIN_USERNAME / ADMIN_PASSWORD
$b = "http://localhost:8080/api/v1"

# Por que esta vaga?
Invoke-RestMethod "$b/jobs/<id>/evaluation" -Credential $c | Select score, classification, summary

# Vagas ocultas e o motivo
(Invoke-RestMethod "$b/jobs/recent?days=30&visibility=ARCHIVED&size=50" -Credential $c).content |
  Select title, matchScore, hiddenReason

# Registrar candidatura e mover no Kanban
$app = Invoke-RestMethod -Method Post "$b/applications/from-job/<jobId>" -Credential $c
Invoke-RestMethod -Method Post "$b/applications/$($app.id)/status" -Credential $c -ContentType "application/json" `
  -Body '{"status":"APPLIED","note":"Enviada pelo site"}'
```

---

## 17. Modelo de dados

Schema versionado pelo **Flyway** (`ddl-auto: none`). Bancos criados antes do Flyway recebem baseline em V1 e
aplicam as migrações pendentes.

| Migração | Conteúdo |
|---|---|
| `V1__baseline.sql` | `companies`, `job_sources`, `collection_runs`, `jobs`, `notifications` |
| `V2__career_platform.sql` | Colunas de avaliação em `jobs`; `candidate_profiles`, `skills`, `work_experiences`, `resumes`, `job_posting_versions`, `job_matches`, `salary_estimates`, `salary_sources`, `applications`, `application_events`, `ai_analyses`, `audit_log` |
| `V3__users_and_settings.sql` | `app_users`, `user_settings`, `jobs.hidden_reason`, `user_id` em `candidate_profiles` e `applications` |
| `V4__user_feedback.sql` | `user_feedback` com rótulo, motivo, texto livre e snapshot de score/visibilidade/scoring |
| `V5__multi_user.sql` | `user_job_matches`, `user_job_states`, login real, tokens de reset, notificações por usuário, consentimento sensível e Telegram por usuário |
| `V6__radar_digest.sql` | `apply_clicked_at`, digest diário (`digest_enabled`, `digest_hour`, `last_digest_at`) e `notifications.job_id` opcional |
| `V7__terms_acceptance.sql` | Versão e data de aceite de termos/privacidade em `app_users` |

### Tabelas principais

| Tabela | Conteúdo-chave |
|---|---|
| `jobs` | Vaga global: identificação e hashes; conteúdo; normalização (senioridade, modalidade); trilha/oportunidade; salário (`salary_min/max`, `contract_type`); status global (`OPEN`, `CLOSED`, `REPUBLISHED`); datas (`published_at`, `first_seen_at`, `last_seen_at`, `closed_at`). Colunas legadas de estado individual (`favorite`, `notified`, `urgent`, `archived`, `discarded`, `hidden_reason`, `match_score`, `devsecops_score`) ficam no banco com defaults para compatibilidade, mas não são mais a fonte da verdade |
| `user_job_matches` | Score, score DevSecOps, visibilidade, motivo de ocultação, urgência e versões de perfil/configuração/scoring por usuário e vaga |
| `user_job_states` | Favorito, descartado, visto, notificado e clique no link oficial por usuário e vaga |
| `companies` | Nome, slug único, categoria (`BANK`, `FINTECH`, `TECH`, `AGGREGATOR`, `DISCOVERED`), prioridade (1 = alvo) |
| `job_sources` | Tipo, endpoint, configuração, intervalo, próxima execução, falhas, circuit breaker, `priority` |
| `collection_runs` | Execuções de coleta |
| `job_posting_versions` | Versões anteriores do anúncio |
| `job_matches` | Histórico de avaliações por usuário (versão do perfil e das regras, hash, JSON completo) |
| `user_feedback` | Rótulos `RELEVANT`/`IRRELEVANT`, motivo, texto livre e snapshot da avaliação no momento do rótulo |
| `notifications` | Outbox por usuário/canal/tipo, status, tentativas, próxima tentativa, erro e `dedupe_key` único |
| `app_users` | Usuários (e-mail único, papel `OWNER`/`USER`, BCrypt, Google subject, verificação, status, último login, aceite de termos) |
| `password_reset_tokens` | Tokens hashados de redefinição de senha |
| `user_settings` | Configurações de vagas por usuário (listas em texto; versão), consentimento, Telegram, notificações e digest |
| `candidate_profiles`, `skills`, `work_experiences`, `resumes` | Perfil por usuário |
| `applications`, `application_events` | Candidaturas e linha do tempo por usuário |
| `audit_log` | Auditoria (perfil, currículo, candidaturas, descarte, configurações) |
| `ai_analyses` | Reservada para a camada de IA (cache por hash, tokens, versão do prompt) |
| `salary_estimates`, `salary_sources` | Reservadas para a estimativa salarial |

As migrações novas usam chaves estrangeiras onde há relação direta com usuários/vagas; parte do schema legado
continua sem FKs físicas e a aplicação faz a limpeza dos órfãos.

---

## 18. Rotinas de inicialização e agendadas

### 18.1 Startup (em ordem)

| Ordem | Rotina | O que faz |
|---|---|---|
| — | `DatabaseMigrationConfig` + Flyway | Se `MIGRATE_FROM_H2` estiver definido, importa H2→PostgreSQL antes das migrações finais; depois aplica migrações pendentes |
| 1 | `ProfileSeeder` | Cria o perfil inicial (só se não existir) |
| 2 | `OwnerCredentialsBootstrap` | Garante o hash BCrypt do OWNER a partir de `ADMIN_PASSWORD` ou gera senha temporária |
| 3 | `JobInfoBackfill` | Extrai salário/contrato/benefícios de vagas antigas sem esses dados |
| 4 | `AccountBootstrap` | Garante o usuário dono e as configurações dele; vincula perfil/candidaturas sem dono; copia estado legado de `jobs` para `user_job_states` do OWNER e zera o legado |
| 5 | `DuplicateJobCleanup` | Remove duplicatas antigas |
| 6 | `RescoreRunner` | Reavaliação completa (senioridade, score, visibilidade, urgência) |
| 7 | `RetentionStartupRunner` | Limpeza por idade |
| último | `DataSeeder` | Cria/atualiza empresas e fontes; marca as prioritárias |
| após "ready" | `CollectionScheduler` | Varredura prioritária e depois fluxo normal |

### 18.2 Agendadas

| Rotina | Frequência | Função |
|---|---|---|
| `CollectionScheduler.schedulePendingSources` | 30 s | Coleta fontes vencidas (prioritárias primeiro) |
| `NotificationWorker.processQueue` | 15 min | Envia notificações pendentes |
| `DigestService.run` | hora em hora, minuto 2, `America/Sao_Paulo` | Enfileira resumo diário dos usuários no horário configurado |
| `JobRetentionService.purgeExpiredJobs` | 24 h | Limpeza por idade |
| `JobClosureService.closeStaleJobsPeriodically` | 6 h (1ª após 5 min) | Encerramento por inatividade |
| `ApplicationReminderWorker.sendDueReminders` | 1 h (1ª após 2 min) | Lembretes de candidatura |

As tarefas agendadas rodam em uma única thread do Spring, uma de cada vez. A reavaliação disparada por
mudança de perfil/configurações roda de forma assíncrona, depois do commit.

---

## 19. Segurança e privacidade

| Tema | Implementação |
|---|---|
| Autenticação | Usuários no banco (`app_users`) com BCrypt; login por formulário, HTTP Basic para scripts e Google OIDC quando configurado |
| Cadastro e senha | Cadastro pode exigir convite; redefinição usa `password_reset_tokens`; com SMTP, o link é enviado por e-mail; sem `MAIL_HOST`, só vai para log com `AUTH_LOG_RESET_LINKS=true` |
| Enumeração de contas | Pedido de redefinição responde de forma assíncrona: o tempo da resposta não revela se o e-mail existe |
| Sessão e CSRF | Cookie `HttpOnly`, `SameSite=Strict`; CSRF por cookie `XSRF-TOKEN` + header `X-XSRF-TOKEN`; HTTP Basic é isento de CSRF |
| Rate limit | `AttemptLimiter` + `AuthRateLimitFilter`: login, cadastro e esqueci/redefinir senha retornam 429 após 10 tentativas em 15 min por padrão |
| Autorização | API autenticada; `/api/v1/admin/**`, `/h2-console/**` e actuator (exceto health) só para `OWNER`; sem sessão na API = 401 JSON; navegador = `/app/#/login` |
| Isolamento multiusuário | Perfil, configurações, candidaturas, feedback, estados de vaga, notificações, listagens e estatísticas filtram pelo usuário atual; recurso de outro usuário retorna 404 |
| Segredos | Só em variáveis de ambiente/`.env` (no `.gitignore`); a chave de IA nunca é registrada em log |
| SSRF | `SafeHttpClient` aceita só http/https e bloqueia loopback, rede privada, link-local e endereço "qualquer" |
| Coleta responsável | Sem bypass de CAPTCHA/login; respeita `robots.txt` da Gupy; pausas entre páginas; circuit breaker; retry só em 408/429/5xx |
| Uploads | Até 10 MB; verificação de assinatura (PDF/DOCX); limite de 20 MB descompactado (zip bomb); texto até 200 mil caracteres; nome do arquivo sanitizado; PDF com senha recusado |
| Validação | Bean Validation em todos os DTOs; erros padronizados (ProblemDetail) |
| LGPD | Só o texto do currículo é guardado; currículo pode ser excluído; dados da conta podem ser exportados em JSON e excluídos; OWNER não pode apagar a própria conta; grupos afirmativos exigem consentimento explícito e são apagados ao revogar |
| Auditoria | `audit_log` (perfil, skills, experiências, currículo, candidaturas, descarte/restauração, configurações, `ACCOUNT_EXPORTED`, `ACCOUNT_DELETED`) |
| Termos e privacidade | Versão atual `2026-10`; cadastro exige aceite; contas antigas/Google passam por gate de aceite; aceite fica em `app_users.terms_version` e `terms_accepted_at`. Textos são template inicial e exigem revisão jurídica antes de abertura pública |
| CI e scans | GitHub Actions roda backend (`mvn -B test`, com upload de Surefire em falha), frontend (`npm ci`, typecheck, testes, build e `npm audit --omit=dev --audit-level=high`), build da imagem Docker, Trivy em HIGH/CRITICAL (report-only) e gitleaks |
| Dependabot | Atualizações para Maven (`/backend`), npm (`/frontend`), GitHub Actions e Docker |
| Conteúdo externo | Texto de vaga tratado como dado; nunca executado. Na IA: delimitado e com verificação de evidências (seção 23) |

**Pendências da especificação:**
- criptografia de dados sensíveis em repouso;
- billing e gestão comercial de assinatura.

---

## 20. Testes

### Backend (JUnit 5): 209 testes

| Suíte | Cobre |
|---|---|
| `ApiIntegrationTest` | API ponta a ponta com MockMvc, segurança e H2 em memória, sem rede: perfil, currículo, Kanban, descarte, avaliação, configurações (ocultar e devolver vagas, prévia, validação), `/me`, autenticação |
| `AuthIntegrationTest` | Cadastro, login, logout, CSRF, reset de senha, rate limit, troca de senha e Google ligado/desligado |
| `AccountDataTest` | Exportação LGPD, exclusão de conta, bloqueio de exclusão do OWNER e limpeza/scrub dos dados pessoais |
| `MultiUserIsolationTest` | Critérios de aceite multiusuário: rankings diferentes, favorito/descarte isolados, vaga oculta para A disponível para B, 404 em recurso de outro usuário |
| `RadarAndDigestTest` | Radar por janela, marcação de abertura/clique e resumo diário |
| `NotificationWorkerTest` | Entrega por canal, digest por e-mail/Telegram e retry/backoff |
| `FeedbackServiceTest` | Rótulos, snapshots e métricas de qualidade |
| `H2DataImporterTest` | Importação H2→PostgreSQL: ordem, colunas comuns, idempotência e contagens |
| `CollectionServiceIngestTest` | Ingestão com coletor falso: avaliação completa, versões, outra fonte não sobrescreve, encerramento por feed, feed vazio, inatividade; deduplicação (categoria de título sem id externo, mesmo link, mesmo id externo em outra busca, id de ATS por empresa, anúncios de título igual que não se sobrescrevem, vaga fundida que continua aberta) |
| `DuplicateJobCleanupTest` | Limpeza de cópias no startup: mesmo link sem id externo, mesmo id externo no mesmo site, id de ATS por empresa e preservação da favorita |
| `HtmlCollectorTest` | Título das fontes HTML: `<h1>` da página da vaga, cache entre coletas, slug do link e cabeçalho dentro do link |
| `LinkedInCollectorTest` | Data de publicação no fuso do Brasil e ciclo de varreduras (janela completa → 3 de 24 h → completa) |
| `JobAlertServiceTest` | Alerta calado só para a mesma vaga (título real e cidade); outra vaga da mesma empresa e agregadores geram alerta |
| `JobPreferenceFilterTest` | Cada regra das configurações, 13 cenários de local/modalidade, afirmativas, combinações |
| `AffirmativeActionFilterTest` | Detecção de grupos, elegibilidade, frases genéricas que não excluem |
| `PrioritySearchMatcherTest` | URGÊNCIA: empresa, cargo de entrada, tecnologia, score mínimo |
| `MatchingServiceTest`, `ApplicationProfileScoringTest` | Score 2.1 com perfil de teste e com o `application.yml` real |
| `GupyCollectorTest` | Parser do `__NEXT_DATA__`, paginação, formato antigo, conversão de endpoints |
| `JobRetentionQueryTest` | Limpeza por idade, favoritas, candidaturas, arquivamento |
| `JobNormalizerTest`, `JobInfoExtractorTest` | Senioridade (inclui Jovem Aprendiz), modalidade, salário/benefícios |

SMTP também foi validado com servidor local real: assunto UTF-8 e link de redefinição de senha.

### Frontend (Vitest): 19 testes

Cobrem regras puras e fluxos principais do app React (configurações, radar/detalhe, perfil, candidaturas,
conta e autenticação).

```powershell
cd backend;  ..\.tools\apache-maven-3.9.9\bin\mvn.cmd test
cd frontend; npm.cmd run typecheck; npm.cmd test
```

---

## 21. Operação e solução de problemas

| Sintoma | Causa provável | O que fazer |
|---|---|---|
| Log com `HTTP 429` ou página de verificação no LinkedIn | Excesso de requisições a partir do seu IP | Aguardar; aumentar `polling_interval_seconds` das fontes LinkedIn; reduzir `pages` |
| `Página da Gupy sem __NEXT_DATA__` | A Gupy mudou o layout | Ajustar o `GupyCollector` |
| Fonte não coleta | Circuit breaker aberto (5 falhas) | Ver `GET /admin/sources/{id}/runs`; volta sozinha em 30 min |
| Vaga sumiu do painel | Oculta pelas configurações, descartada ou removida por idade | `GET /api/v1/jobs/recent?days=30&visibility=ARCHIVED` mostra o `hiddenReason` |
| Muitas vagas ocultas | Regras restritivas | Ajustar em `/app/#/settings` olhando a prévia |
| Nenhum alerta no Telegram | Token/chat ausentes, vaga oculta ou já notificada | Conferir `.env` e `/api/v1/stats` (`notificationsFailed`) |
| Senha do OWNER não funciona | `ADMIN_PASSWORD` não carregada ou alterada fora do `run.ps1` | Rodar via `.\run.ps1`; trocar `ADMIN_PASSWORD` e reiniciar sincroniza o hash |
| Esqueci a senha e não recebi e-mail | SMTP desligado, `MAIL_*` incorreto ou servidor recusou a mensagem | Conferir `MAIL_HOST`, porta, usuário, senha, `MAIL_FROM` e STARTTLS; ver o erro no log. Em desenvolvimento sem SMTP, definir `AUTH_LOG_RESET_LINKS=true` |
| Digest diário não chegou por e-mail | Usuário sem Telegram e SMTP ausente/incorreto, ou sem vagas elegíveis | Conferir `MAIL_*`, `digestEnabled`, `digestHour`, canal no log e notificações pendentes/falhas |
| Login/cadastro retorna 429 | Muitas tentativas no período | Aguardar a janela de 15 min ou ajustar `job-hunter.auth.max-attempts`/`attempt-window-minutes` |
| `/app` mostra 404 | Frontend não gerado | `cd frontend; npm.cmd install; npm.cmd run build` |
| `npm` bloqueado no PowerShell | Política de execução de scripts | Usar `npm.cmd` |
| `setup-postgres.ps1` bloqueado | Política de execução de scripts | `powershell -ExecutionPolicy Bypass -File .\scripts\setup-postgres.ps1` |
| Falha de conexão PostgreSQL | `DB_URL`, usuário/senha ou serviço PostgreSQL incorretos | Conferir `.env`, testar `psql`, rerodar `scripts\setup-postgres.ps1` se necessário |
| Importação H2→PostgreSQL foi ignorada | Destino já tem dados | Usar `.\run.ps1 -MigrateFromH2 -Overwrite` se quiser apagar o destino antes |
| Banco travado | Outra instância aberta | Fechar a instância (o H2 usa `AUTO_SERVER`, mas cópias de arquivo exigem a aplicação parada) |

Logs: console da aplicação. Mensagens úteis:
- `Coleta finalizada`
- `🚨 URGÊNCIA`
- `Reavaliação (...)`
- `Resumo diário enfileirado`
- `Retenção:`
- `Encerramento:`
- `Contas:`

---

## 22. Limitações reais das fontes e dos dados salariais

- **LinkedIn:** não há API pública para busca de vagas. O sistema usa o endpoint *guest*, que limita volume
  (429), pode exigir verificação e pode mudar sem aviso. Só os primeiros resultados de cada busca são lidos
  (até 50 por coleta no padrão de 5 páginas, por relevância — a ordenação por data é ignorada). Buscas que enchem as páginas alternam
  com a janela das últimas 24 h para alcançar as vagas novas; em 24/11/2026 cerca de 60% das tentativas eram
  barradas por 429.
- **Gupy:** a API JSON pública foi desativada; a página de busca funciona, mas depende do layout. As buscas
  por nome de empresa (C6, PicPay, XP, BTG, Inter) retornam zero vagas — essas empresas só chegam pelas buscas
  do LinkedIn.
- **InfoJobs:** só a primeira página de cada busca é lida (o site não pagina por parâmetro de URL) e o anúncio
  não informa a empresa.
- **Nubank e CloudWalk:** as fontes dedicadas deixaram de funcionar (quadro do Greenhouse vazio; Lever com
  HTTP 404) e foram desativadas. O Nubank segue coberto pelo LinkedIn; a CloudWalk está sem fonte dedicada.
- **Indeed e Glassdoor:** sem API pública para este uso. Ficam de fora até haver um provedor autorizado.
- **Greenhouse, Lever, Workday, SmartRecruiters:** estáveis e oficiais, mas cada empresa precisa ser cadastrada.
  SmartRecruiters ainda não tem coletor.
- **Salários:**
  - só existem os valores que as próprias vagas divulgam (minoria);
  - dados públicos (CAGED/RAIS) são agregados por ocupação e chegam com atraso;
  - Glassdoor e Levels.fyi não podem ser coletados.

  A futura estimativa terá de trabalhar com amostras pequenas e mostrar **"baixa confiança"** ou
  **"estimativa indisponível"** em vez de inventar números.
- **Datas de publicação:** algumas fontes não informam. Nesse caso vale a data da primeira coleta.

---

## 23. Camada de IA (em construção)

**Estado atual:**
- **Já existe:** configuração (`job-hunter.ai.*`), tabela `ai_analyses`, cliente da API OpenAI e tratamento de
  erros.
- **Fora do controle de versão:** os arquivos do pacote `ai`, por estarem incompletos.
- **Ainda não existe:** nenhuma análise é feita e nenhuma rota de IA está exposta.

**Desenho aprovado:**
- **Provedor:** OpenAI na nuvem (`gpt-4o-mini` ou similar), via `AI_BASE_URL`/`AI_API_KEY`/`AI_MODEL`. O cliente
  é compatível com APIs no padrão OpenAI (Azure OpenAI, Ollama).
- **Primeira entrega: análise da vaga:**
  - resumo;
  - requisitos obrigatórios e diferenciais;
  - senioridade real e engenharia × operacional;
  - exigências eliminatórias;
  - alinhamento DevSecOps e potencial de crescimento;
  - competências atendidas, ausentes e transferíveis;
  - riscos, incertezas e recomendação.
- **Saída estruturada:** JSON Schema (`strict`).
- **Evidências verificadas:** todo trecho citado precisa existir no texto da vaga. Se não existir, é descartado e
  vira "incerto".
- **A IA não altera o score:** aparece como segunda opinião ao lado dele.
- **Custo:**
  - cache por hash (prompt + modelo + conteúdo da vaga + versão do perfil);
  - limite diário de tokens (200 mil ≈ 50 análises);
  - descrição limitada a 12 mil caracteres;
  - análise automática desligada por padrão (quando ligada: score ≥ 75, até 5 por ciclo).
- **Segurança:**
  - texto da vaga delimitado e tratado como dado;
  - o modelo não tem ferramentas nem executa ações;
  - a chave nunca vai para log;
  - só o mínimo do perfil é enviado (skills, níveis, objetivo); nome e contatos não.
- **Próximas fases:**
  - "Por que esta vaga?" em texto;
  - currículo × vaga (palavras-chave de ATS, perguntas de entrevista);
  - assistente de carreira, só com dados verificáveis.

---

## 24. Preparação para SaaS

**Pronto:**
- usuários no banco (`app_users`) com `OWNER`/`USER`, BCrypt, Google opcional e reset de senha;
- cadastro com opção de convite;
- `/api/v1/me`, troca/criação de senha, aceite de termos, exportação LGPD e exclusão da conta;
- vagas globais, com `user_job_matches` e `user_job_states` por usuário;
- perfil, configurações, candidaturas, feedback, listagens, estatísticas e notificações filtrados por usuário;
- isolamento com 404 ao acessar recurso de outro usuário;
- Telegram por usuário e digest diário;
- e-mail transacional por SMTP para reset de senha e fallback do digest diário;
- termos de uso e política de privacidade com aceite versionado;
- consentimento explícito para grupos afirmativos;
- PostgreSQL com script de setup e importação H2→PostgreSQL;
- Dockerfile multi-stage, Docker Compose, CI no GitHub Actions, Trivy, gitleaks e Dependabot.

**Pendente para produto SaaS completo:**
- cobrança/billing;
- camada de IA ligada ao fluxo.

---

## 25. Roadmap

| Fase | Item | Estado |
|---|---|---|
| 0 | Feedback do usuário e métricas de qualidade do ranking | ✅ |
| 1 | Multiusuário real: autenticação, isolamento, estado de vaga por usuário e PostgreSQL | ✅ |
| 1 | Telas React: login, radar, lista, detalhe ("por que esta vaga"), perfil, currículo, candidaturas e configurações | ✅ |
| 1 | Resumo diário e métricas piloto (`seenAt`, `applyClickedAt`) | ✅ |
| 1 | Termos de uso e política de privacidade com aceite versionado | ✅ |
| Infra | Docker/Compose, CI/CD (GitHub Actions), auditoria de dependências, scan de imagem/segredos e Dependabot | ✅ |
| 1 | Camada de IA: análise estruturada da vaga | 🟡 em construção |
| 2 | Estimativa salarial (faixas conservadora/provável/otimista, confiança, fontes) | ⏳ |
| 2 | Avaliação estratégica de empresas | ⏳ |
| 2 | Comparação de oportunidades | ⏳ |
| 3 | Integração com calendário | ⏳ |
| 3 | Currículo × vaga, preparação para entrevistas | ⏳ |
| 4 | Assistente conversacional, personalização por feedback | ⏳ |
| Infra | Observabilidade de produção | ⏳ |
| SaaS | Billing, planos, operação LGPD e onboarding público | ⏳ |
| Fontes | SmartRecruiters; provedores autorizados para Indeed/Glassdoor | ⏳ |

---

## 26. Histórico de mudanças

| Commit | Data | Mudança |
|---|---|---|
| `auditoria-coleta` | 2026-11-24 | Auditoria da coleta: identidade e deduplicação (fontes HTML sem id externo, mesmo id externo em buscas diferentes, limpeza das cópias no startup); título das fontes HTML lido na página da vaga; "Publicadas hoje" pelo dia no Brasil; alerta calado só para a MESMA vaga; paginação de Gupy, Workday e Vagas.com; varreduras de 24 h no LinkedIn; só o mesmo anúncio atualiza o conteúdo (fim das versões em série); vaga fundida não é mais encerrada enquanto um dos anúncios estiver no quadro; fontes "Nubank Greenhouse" e "CloudWalk Lever" desativadas; novas buscas para os cargos-alvo de DevOps/SRE/Cloud e segurança/AppSec (2 no LinkedIn, 5 na Gupy, 2 no Vagas.com) |
| `evolucao-saas` | 2026-10-15 | Base SaaS multiusuário: feedback/qualidade, autenticação real, PostgreSQL + importação H2, radar/digest React, scoring 2.1, estado e notificações por usuário |
| `25dc3ea` | 2026-10-15 | Frontend React + TypeScript + Tailwind com a tela de Configurações |
| `a4058d4` | 2026-10-15 | Configurações de vagas por usuário (base SaaS); filtro que oculta e devolve vagas |
| `931744d` | 2026-10-15 | Painel com descarte e Kanban; Jovem Aprendiz = estágio; README |
| `f4e2906` | 2026-10-15 | Gupy restaurada pela página pública de busca |
| `53a731e` | 2026-10-15 | APIs de perfil/currículo, candidaturas (Kanban) e histórico das vagas |
| `49f9ddb` | 2026-10-15 | Coleta com avaliação completa; versões; detecção de vagas encerradas |
| `fe67363` | 2026-10-15 | Retenção não apaga mais vagas arquivadas; oculta arquivadas/descartadas |
| `1cc786b` | 2026-10-15 | Score multicritério v2, perfil, Flyway, busca prioritária, retenção, filtros afirmativos |
| `e72249b` | 2026-07-28 | Primeiro commit (monitor de vagas com Telegram) |

---

## 27. Glossário

| Termo | Significado |
|---|---|
| **Score** | Compatibilidade 0–100 da vaga com o perfil e o objetivo de carreira |
| **Score DevSecOps** | 0–100: quanto a vaga aproxima de DevSecOps |
| **Trilha** | Área profissional da vaga (`CareerTrack`) |
| **Oculta / arquivada** | Fora das suas regras; não aparece nem notifica, mas volta se as regras mudarem |
| **Descartada** | Escondida por você manualmente |
| **Encerrada** | Saiu do quadro da empresa ou não é vista há 21 dias |
| **URGÊNCIA** | Vaga de entrada, de tecnologia, em empresa-alvo, com score ≥ 60 |
| **Fonte prioritária** | Coletada antes das demais no startup |
| **Feed completo** | Fonte que devolve todas as vagas da empresa (Greenhouse, Lever) |
| **Dono (OWNER)** | Usuário principal da instância; tem acesso a admin, H2 e actuator |
| **Materialização** | Criação do match/estado de uma vaga para um usuário depois do pré-filtro |
| **Radar** | Lista curta das melhores vagas abertas e visíveis para o usuário |
| **Digest** | Resumo diário com até 5 vagas novas no horário escolhido |
| **Feedback** | Rótulo relevante/irrelevante usado para medir a qualidade do ranking, sem esconder a vaga |
| **Outbox** | Fila de notificações gravada no banco antes do envio |
| **Incerteza** | Informação ausente registrada explicitamente, nunca suposta |
