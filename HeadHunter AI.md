# HeadHunter AI: documentação completa do sistema

> **HeadHunter AI** (código: `job-hunter`) é um headhunter pessoal: coleta vagas de tecnologia em várias
> fontes, normaliza, avalia a compatibilidade com o seu perfil e objetivo de carreira (evolução para
> **DevSecOps**), esconde o que não interessa, avisa no Telegram o que interessa e acompanha suas candidaturas.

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
   → Aplicar as suas regras (ocultar / mostrar) → Notificar no Telegram → Acompanhar candidaturas
```

- **Coleta** de cerca de 100 buscas e quadros de empresas (LinkedIn, Gupy, Greenhouse, Lever, Workday, Vagas.com,
  InfoJobs, oTrainee), a cada 15 minutos por fonte.
- **Avaliação explicável**: seis critérios com pesos configuráveis, evidências tiradas do texto da vaga,
  competências atendidas, ausentes e transferíveis, riscos e incertezas explícitas.
- **Configurações por usuário**: nível, modalidade, cidades, áreas, vagas afirmativas, score mínimo, termos e
  empresas excluídos. O que não cumpre as regras fica oculto, com o motivo registrado, e volta sozinho se as regras mudarem.
- **Alertas no Telegram**, com destaque **🚨 URGÊNCIA** para vagas de entrada em empresas-alvo.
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
| Score de alinhamento DevSecOps | ✅ | 0–100, por trilha + sinais |
| Engenharia × operacional | ✅ | `OpportunityType` |
| Incerteza explícita | ✅ | Lista `uncertainties` em cada avaliação |
| Histórico/reavaliação ao mudar o perfil | ✅ | `job_matches` + reavaliação automática |
| Configurações de vagas por usuário | ✅ | Tela React `/app/#/settings` + API |
| Perfil do candidato e importação de currículo | 🟡 | API completa; **tela ainda não existe** no React |
| Kanban de candidaturas | 🟡 | API completa e botão no painel clássico; **tela Kanban ainda não existe** |
| Notificações Telegram | ✅ | Com retry e deduplicação |
| Notificação por e-mail | ⏳ | |
| Dashboard React completo (lista, detalhe, comparação) | ⏳ | Hoje: painel clássico em `/` + Configurações em `/app` |
| Camada de IA (análise da vaga, assistente) | 🟡 | Configuração, tabela e cliente OpenAI iniciados; **não ligada** (seção 23) |
| Estimativa salarial | 🟡 | Só interpreta salário divulgado; tabelas `salary_estimates`/`salary_sources` prontas, sem cálculo |
| Avaliação estratégica de empresas | 🟡 | Prioridade da empresa e lista banco/fintech/big tech; sem análise de maturidade |
| Multiusuário (SaaS) | 🟡 | Usuários e configurações por usuário; login e dados ainda de um usuário (seção 24) |
| Docker / CI/CD | ⏳ | |
| PostgreSQL | 🟡 | Perfil `postgres` e driver prontos; padrão continua H2 em arquivo |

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
                         │  preferences (regras do usuário: oculta/mostra) ◄── account (usuários)           │
                         │       │                                                                          │
                         │       ▼                                                                          │
  Telegram  ◄────────────│  notification (outbox + worker)        tracking (candidaturas/Kanban)            │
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
| `account` | Usuários (`app_users`), dono da instância, usuário da requisição, `/api/v1/me` |
| `profile` | Perfil do candidato, skills, experiências, importação de currículo |
| `tracking` | Candidaturas, eventos, lembretes |
| `notification` | Outbox de notificações, worker, cliente Telegram, templates |
| `salary` | Interpretação de salário divulgado (`SalaryParser`) |
| `ai` | Camada de IA (**em construção, fora do controle de versão**; seção 23) |
| `shared` | Segurança, HTTP seguro, auditoria, erros, seeds, runners de startup, frontend |

### 3.3 Tecnologias

| Camada | Tecnologia |
|---|---|
| Backend | Java 21, Spring Boot 3.3.5 (Web, Data JPA, Validation, Security, Actuator) |
| Banco | H2 2.2 (arquivo, modo PostgreSQL) por padrão; PostgreSQL via perfil `postgres` |
| Migrações | Flyway (`db/migration/V1..V3`) |
| Coleta/HTML | `java.net.http` (via `SafeHttpClient`), Jsoup 1.18, Jackson |
| Currículo | PDFBox 3.0.3 (PDF); leitura própria de DOCX (ZIP + XML) |
| Frontend | React 19, TypeScript 5.9, Vite 8, Tailwind CSS 4, React Router 7 (hash), Vitest 5 |
| Painel clássico | HTML + JS puro em `backend/src/main/resources/static/index.html` |
| Notificações | Telegram Bot API |
| Testes | JUnit 5, AssertJ, Spring Boot Test, MockMvc, Spring Security Test, Vitest |

### 3.4 Estrutura de pastas

```
job_hunter/
├── HeadHunter AI.md            ← este documento
├── README.md                   ← guia rápido
├── run.ps1                     ← carrega .env, gera o frontend e sobe o backend
├── .env / .env.example         ← segredos locais (o .env nunca é versionado)
├── backend/
│   ├── pom.xml
│   ├── data/                   ← banco H2 (jobhunter.mv.db) — não versionado
│   └── src/
│       ├── main/java/com/jobhunter/...      (módulos da seção 3.2)
│       ├── main/resources/application.yml   (configuração)
│       ├── main/resources/application-postgres.yml
│       ├── main/resources/db/migration/     (Flyway V1, V2, V3)
│       ├── main/resources/static/index.html (painel clássico)
│       └── test/java/...                    (testes)
└── frontend/
    ├── package.json, vite.config.ts, tsconfig.json, index.html
    ├── src/api/        (cliente HTTP e tipos da API)
    ├── src/components/ (Card, CheckboxCard, Toggle, TagInput, Button)
    ├── src/lib/        (regras puras da tela + testes)
    ├── src/pages/      (SettingsPage)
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

### 4.2 Primeira execução (Windows)

```powershell
# 1. Configure os segredos
Copy-Item .env.example .env
notepad .env        # TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID, ADMIN_USERNAME, ADMIN_PASSWORD

# 2. Suba tudo (gera o frontend e inicia o backend)
.\run.ps1
```

O `run.ps1`:
1. carrega cada `CHAVE=valor` do `.env` como variável de ambiente do processo;
2. se houver `npm.cmd`: `npm install` (só na primeira vez) e `npm run build` em `frontend/`;
3. executa `mvn spring-boot:run` dentro de `backend/`.

### 4.3 Acesso

| Endereço | O quê |
|---|---|
| `http://localhost:8080/` | Painel clássico de vagas (login com `ADMIN_USERNAME`/`ADMIN_PASSWORD`) |
| `http://localhost:8080/app/#/settings` | App React: Configurações de vagas |
| `http://localhost:8080/api/v1/...` | API REST (sessão do navegador ou HTTP Basic) |
| `http://localhost:8080/h2-console` | Console do banco H2 (JDBC URL: `jdbc:h2:file:./data/jobhunter`, usuário `sa`, senha vazia) |
| `http://localhost:8080/actuator/health` | Health check (público) |

> Sem `ADMIN_PASSWORD`, uma senha aleatória é gerada a cada execução e aparece no log
> (`Senha gerada para esta execução: ...`).

### 4.4 Desenvolvimento do frontend

```powershell
cd frontend
npm.cmd install
npm.cmd run dev        # http://localhost:5173/app/ — encaminha /api, /login e /logout para :8080
npm.cmd run typecheck  # checagem de tipos
npm.cmd test           # Vitest
npm.cmd run build      # gera dist/app (servido pelo backend em /app)
```

Faça login primeiro (em `http://localhost:5173/login`, que é encaminhado ao backend) para a sessão valer no Vite.

### 4.5 Testes e build do backend

```powershell
cd backend
..\.tools\apache-maven-3.9.9\bin\mvn.cmd test                 # todos os testes
..\.tools\apache-maven-3.9.9\bin\mvn.cmd -DskipTests package  # gera target/job-hunter-0.1.0.jar
java -jar target\job-hunter-0.1.0.jar                         # executa o jar
```

### 4.6 PostgreSQL (opcional)

```powershell
$env:SPRING_PROFILES_ACTIVE = "postgres"
$env:DB_URL = "jdbc:postgresql://localhost:5432/jobhunter"
$env:DB_USERNAME = "jobhunter"
$env:DB_PASSWORD = "..."
.\run.ps1
```

O Flyway cria o schema completo (V1→V3). Com o perfil `postgres`, o console H2 é desligado.
Não há migração automática de dados do H2 para o PostgreSQL.

---

## 5. Configuração

### 5.1 Variáveis de ambiente (`.env`)

| Variável | Obrigatória | Uso |
|---|---|---|
| `ADMIN_USERNAME` | recomendada | Usuário de login e e-mail do **dono** da instância (padrão `lijenko@admin.com`) |
| `ADMIN_PASSWORD` | recomendada | Senha de login (sem ela, senha aleatória por execução) |
| `TELEGRAM_BOT_TOKEN` | para alertas | Token do bot (BotFather) |
| `TELEGRAM_CHAT_ID` | para alertas | Chat que recebe os alertas |
| `SPRING_PROFILES_ACTIVE` | não | `postgres` para usar PostgreSQL |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | com `postgres` | Conexão PostgreSQL |
| `FRONTEND_DIST` | não | Pasta do build do frontend (padrão `file:../frontend/dist/`) |
| `AI_ENABLED`, `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL`, `AI_DAILY_TOKEN_BUDGET`, `AI_AUTO_ANALYZE` | não | Camada de IA (ainda não ligada; seção 23) |

### 5.2 `application.yml`, bloco a bloco (`job-hunter.*`)

| Chave | Padrão | Efeito |
|---|---|---|
| `security.username` / `security.password` | `${ADMIN_USERNAME}` / `${ADMIN_PASSWORD}` | Login único em memória; o usuário também é o dono em `app_users` |
| `scheduler.dispatcher-delay-ms` | `30000` | Intervalo do despachante de coletas (verifica fontes vencidas) |
| `matching.minimum-notification-score` | `60` | Score mínimo para notificar |
| `matching.weights.technical/career/seniority/compensation/company/location` | `30/25/15/15/10/5` | Pesos do score (normalizados se não somarem 100) |
| `closure.stale-after-days` | `21` | Vaga de busca não vista há N dias = encerrada |
| `closure.worker-delay-ms` | `21600000` (6 h) | Ciclo da verificação de inatividade |
| `salary.min-samples` / `salary.lookback-days` | `3` / `180` | Reservado para a estimativa salarial (ainda não usada) |
| `ai.*` | desligada | Camada de IA (seção 23) |
| `retention.enabled` | `true` | Liga a limpeza |
| `retention.max-age-days` | `30` | Vagas publicadas há mais de N dias são removidas |
| `retention.min-score` | `60` | Usado na remoção quando `archive-low-score: false` |
| `retention.keep-favorites` | `true` | Favoritas nunca são removidas |
| `retention.archive-low-score` | `true` | Score baixo arquiva (oculta) em vez de remover |
| `retention.worker-delay-ms` | `86400000` (24 h) | Ciclo da limpeza |
| `priority-search.enabled` | `true` | Liga a busca prioritária/URGÊNCIA |
| `priority-search.min-score` | `60` | Score mínimo para URGÊNCIA |
| `priority-search.max-age-days` | `30` | Idade máxima para alerta urgente |
| `priority-search.companies` | lista | Empresas-alvo (Santander, F1RST, Mercado Livre/Pago, Mastercard, Visa, Nubank, Itaú, BTG, Google, Microsoft, Amazon/AWS) |
| `notifications.worker-delay-ms` | `900000` (15 min) | Ciclo de envio do Telegram |
| `notifications.telegram.enabled` | `true` | Liga o Telegram (sem token, só registra aviso) |
| `applications.reminder-delay-ms` | `3600000` (1 h) | Ciclo dos lembretes de candidatura |
| `profile.desired-roles` | lista | Cargos-alvo **iniciais** (depois o perfil fica no banco) |
| `profile.desired-technologies` | lista | Tecnologias iniciais do perfil |
| `profile.desired-locations` | lista | Locais preferidos iniciais |
| `profile.negative-keywords` | lista | Termos no título que penalizam −80 (Senior, Staff, Lead, Manager, Estágio...) |
| `profile.non-tech-keywords` | lista | Termos de área não-tech (Vendas, Marketing, Logística, Atendimento...) |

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
| `LINKEDIN` | `LinkedInCollector` | Endpoint público *guest* de busca (HTML). Pagina até `pages=N` (padrão 5, máx. 10; 10 vagas/página). Busca a descrição de até 12 vagas novas por execução em `/jobs-guest/jobs/api/jobPosting/{id}`, com pausas de 800 ms (página) e 350 ms (detalhe). Cache de 5.000 ids já enriquecidos | Não é API oficial; sujeito a 429 e páginas de verificação |
| `GUPY` | `GupyCollector` | Página pública `portal.gupy.io/job-search/term=...`, renderizada no servidor; lê o JSON de `__NEXT_DATA__`. 12 vagas/página, `pages=N` (padrão 2, máx. 8). Converte endpoints antigos da API JSON (404) automaticamente | `robots.txt` permite; layout pode mudar |
| `GREENHOUSE` | `GreenhouseCollector` | API pública `boards-api.greenhouse.io/v1/boards/{empresa}/jobs?content=true` | **Feed completo** da empresa |
| `LEVER` | `LeverCollector` | API pública `api.lever.co/v0/postings/{empresa}?mode=json` | **Feed completo** da empresa |
| `WORKDAY` | `WorkdayCollector` | `POST .../wday/cxs/{tenant}/{site}/jobs` com `searchText` (configuração da fonte), 20 resultados; busca a descrição de cada vaga | Santander, Accenture, Citi, Mastercard |
| `VAGAS_COM` | `VagasComCollector` | HTML da busca do Vagas.com | |
| `HTML` | `HtmlCollector` | HTML genérico: filtra links por texto ou `regex:`; `details` busca a descrição; `location=X` fixa o local | InfoJobs e oTrainee |
| `JSON_API`, `RSS` | — | Reservados (sem coletor) | |

O seed (`DataSeeder`) cria cerca de **100 fontes** (fontes extras cadastradas pela API também são coletadas),
divididas em:
- **Buscas por cargo:** desenvolvedor júnior, software engineer, SDE, engenheiro de software (I), backend, Java, full stack, QA, analista de sistemas, IA generativa.
- **Trainee:** tecnologia e busca ampla.
- **Bancos e fintechs:** Itaú, Bradesco, BTG, C6, Inter, Banco do Brasil, Caixa, Safra, Sicredi, Sicoob, Citi, XP, PicPay, PagBank, Nubank.
- **Empresas com quadro próprio:** Nubank, QuintoAndar, Gympass (Greenhouse) e CloudWalk (Lever).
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
   - `identityHash = sha256(empresa | título normalizado | local | externalId)`;
   - `contentHash = sha256(título | descrição | local)`.
3. **Deduplicação** (seção 6.6).
4. **Vaga existente:**
   - atualiza `lastSeenAt` e reabre se estava encerrada (`REPUBLISHED`);
   - completa dados que faltavam (data de publicação, descrição);
   - troca o link do LinkedIn pelo link direto do ATS (sistema de recrutamento da empresa) quando houver;
   - se a **mesma fonte** alterou o conteúdo, guarda a versão anterior (seção 6.7) e reavalia.
5. **Vaga nova:**
   - normaliza senioridade e modalidade e extrai salário, contrato e benefícios;
   - avalia (score + regras do usuário);
   - **só grava** se for recente (≤ 30 dias) e **visível** pelas regras do usuário. As demais voltam no próximo
     ciclo da busca, já com as regras vigentes.
6. **Notificação** (seção 11) e registro no histórico de avaliações.
7. **Feed completo** (Greenhouse/Lever): vagas da fonte ausentes numa coleta bem-sucedida são encerradas.

### 6.5 Cadastro de novas fontes (sem mudar código)

```powershell
$gupy = (Invoke-RestMethod "http://localhost:8080/api/v1/companies?size=500").content | Where-Object slug -eq "gupy-busca"
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/admin/sources -ContentType "application/json" -Body (@{
  companyId = $gupy.id; name = "Gupy: qa junior"; sourceType = "GUPY"
  endpointUrl = "https://portal.gupy.io/job-search/term=qa%20junior"
} | ConvertTo-Json)
```

Configuração por tipo: LinkedIn `pages=N`; Gupy `pages=N`; Workday = texto de busca; HTML =
`filtro|details|location=Brasil` (filtro de link por substring ou `regex:...`).

### 6.6 Deduplicação

Na ordem:
1. mesma fonte + mesmo `externalId`;
2. mesmo `identityHash`;
3. **mesma empresa + mesma chave de título** (título sem acentos e pontuação). Pega a mesma vaga vinda de
   fontes diferentes (ex.: Workday e LinkedIn).

No startup, `DuplicateJobCleanup` remove duplicatas antigas que escaparam dessas regras.
Notificações também têm deduplicação entre fontes (seção 11).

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

Versão das regras: **`SCORING_VERSION = 2.0`** (`MatchingService`).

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
| Área não-tech no título, sem sinais de tecnologia | −70 |
| Termo não-tech no título, mas a vaga cita tecnologia | −15 |
| Senioridade SENIOR | −80 |
| STAFF / PRINCIPAL / INTERN | −100 |

O score final fica entre 0 e 100. Uma vaga afirmativa **não** perde pontos: o score mede só
compatibilidade. Quem decide se ela aparece são as suas configurações (seção 9); o grupo é informado em `risks`.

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

- Cada resultado diferente é gravado em `job_matches`: versão do perfil, versão das regras, totais e o JSON
  completo, com hash para não duplicar.
- **Reavaliação completa** (`JobEvaluationService.reevaluateAll`):
  - roda no startup, quando o perfil muda e quando as configurações mudam;
  - reaplica senioridade, score, trilha, salário, urgência e visibilidade;
  - **não gera notificações retroativas**;
  - pedidos simultâneos são enfileirados, nunca executados em paralelo.

---

## 9. Configurações de vagas (filtros do usuário)

Tela: **`/app/#/settings`**. API: `/api/v1/settings`. Guardadas por usuário em `user_settings`.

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
| Vagas afirmativas: "faço parte de" | Pessoas negras (pretas e pardas), Mulheres, PCD, LGBTQIA+, Pessoas trans, Indígenas, 50+, Refugiadas, Neurodivergentes | Pessoas negras (pretas e pardas) |
| Áreas | as 15 trilhas da seção 8.3 | todas, exceto "Fora de tecnologia" |
| Esconder vagas operacionais | sim/não | não |
| Score mínimo | 0–100 | 60 |
| Termos que escondem a vaga (no título) | lista livre | — |
| Empresas que nunca devem aparecer | lista livre | — |

### 9.2 Como cada regra decide (`JobPreferenceFilter`)

Cada regra violada gera um motivo legível. Todos ficam em `jobs.hidden_reason`.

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

**Sempre visíveis:** favoritas e vagas com candidatura, mesmo fora das regras.

### 9.3 Efeito de salvar

1. A versão das configurações é incrementada e o salvamento vai para a auditoria.
2. Depois do commit, **todas as vagas são reavaliadas**: as que deixam de cumprir as regras ficam ocultas, e as
   que passam a cumprir voltam.
3. Vagas ocultas não são notificadas nem entram em URGÊNCIA.
4. Na coleta, vagas **novas** fora das regras nem são gravadas. Elas voltam no próximo ciclo da busca se as
   regras mudarem.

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
5. está **visível** pelas suas configurações.

O alerta no Telegram começa com **🚨🚨 URGÊNCIA 🚨🚨**. No painel, o card ganha borda vermelha e vai para o topo.

---

## 11. Notificações

- **Outbox:** a coleta enfileira em `notifications`; o `NotificationWorker` envia a cada 15 min, e a varredura
  prioritária envia na hora.
- **Retry:** 5 tentativas com backoff de 30 s, 2 min, 10 min e 1 h; depois disso, `FAILED`.
- **Regras para notificar uma vaga:**
  - ela está visível pelas suas configurações e não foi descartada;
  - score ≥ `matching.minimum-notification-score` (60);
  - foi publicada nos últimos **14 dias** (30 para urgentes), quando a data é conhecida;
  - a mesma empresa e o mesmo título ainda **não** foram notificados por outra fonte;
  - ela nunca foi notificada antes (flag `notified`).
- **Conteúdo:**
  - empresa, cargo e score;
  - nível, local e data de publicação;
  - modalidade, salário, contrato e benefícios;
  - até 6 motivos do score;
  - link de candidatura.
- **Lembretes de candidatura:**
  - mensagem "⏰ Lembrete" quando a próxima etapa está a menos de 24 h;
  - enviado uma vez por agendamento (reagendar a etapa libera um novo lembrete);
  - só para candidaturas ativas.
- **Sem token do Telegram,** as mensagens não são enviadas e o log registra um aviso.

---

## 12. Retenção, arquivamento e encerramento

| Mecanismo | Quando | O que faz |
|---|---|---|
| **Remoção por idade** | startup + 24 h | Remove vagas publicadas (ou vistas pela 1ª vez) há mais de 30 dias, exceto favoritas e com candidatura. Limpa notificações, avaliações e versões órfãs |
| **Ocultação (arquivamento)** | toda avaliação | Vaga fora das configurações (inclusive score baixo) fica `archived` com `hidden_reason`; volta se as regras mudarem |
| **Descarte manual** | botão 🗑 ou API | `discarded`: some das listagens; restaurável |
| **Encerramento por feed** | cada coleta Greenhouse/Lever | Vaga ausente do quadro da empresa → `CLOSED` (feed vazio é ignorado) |
| **Encerramento por inatividade** | a cada 6 h | Vaga não vista há 21 dias → `CLOSED` |
| **Reabertura** | coleta | Vaga encerrada que reaparece → `REPUBLISHED` |

Status de vaga: `OPEN`, `CLOSED`, `REPUBLISHED`. Vagas encerradas continuam visíveis, marcadas com a tag
"⛔ Encerrada".

---

## 13. Perfil do candidato e currículo

- **Perfil** (`candidate_profiles`):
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
  - sugere as tecnologias detectadas, com o trecho de evidência, **sem alterar o perfil**: você confirma via
    `/skills/bulk`;
  - PDF escaneado (imagem) ou protegido por senha não é suportado;
  - o currículo pode ser excluído (LGPD).
- **Tela:** ainda não existe no React; por enquanto, use a API.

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
  - ao criar, a vaga deixa de ficar oculta ou descartada.
- **Campos:** recrutador, contato, próxima etapa e data, pretensão, salário negociado, data de envio, notas,
  feedback.
- **Data de envio:** preenchida automaticamente na primeira mudança para "enviada" ou etapa posterior
  (exceto desistência).
- **Linha do tempo** (`application_events`): criação, mudança de etapa (de → para, com nota), notas, feedback e
  lembretes.
- **Lembretes:** seção 11.
- **Interface:**
  - no painel clássico, o botão 📋 registra a vaga como "Vaga salva";
  - a tela Kanban no React ainda não existe; por enquanto, use a API.

---

## 15. Interfaces web

### 15.1 Painel clássico (`/`)

- **Vagas dos últimos N dias**, ordenadas por score, com as urgentes primeiro.
- **Filtros no navegador:** score mínimo, nível, modalidade, país, empresa (com contagens), só com salário,
  só favoritas e busca textual.
- **Contadores:** vagas visíveis, novas em 24 h, score ≥ 80, candidaturas ativas, em entrevista e notificações.
- **Card da vaga:**
  - empresa, cargo, score e tags (🚨 URGÊNCIA, ⛔ Encerrada, 🛡 DevSecOps, nível, modalidade, local, país);
  - salário, contrato, benefícios e datas;
  - ações: candidatar-se, 📋 Kanban, 🗑 descartar, ⭐ favoritar.
- **Link** "⚙ Configurações" para o app React.

### 15.2 App React (`/app`)

- **Shell:** cabeçalho com navegação (Vagas → painel clássico; Configurações), usuário logado e Sair.
- **Configurações** (`/#/settings`):
  - seções Nível, Modalidade e local, Vagas afirmativas, Áreas (agrupadas em "Rumo a DevSecOps", "Engenharia"
    e "Outras") e Score e exclusões;
  - rodapé fixo com a prévia ao vivo ("Com estas regras: X de Y vagas visíveis (hoje Z)") e a contagem por regra;
  - ações: Restaurar padrão, Desfazer e Salvar;
  - validação no cliente e no servidor.
- **Componentes reutilizáveis:** `Card`, `CheckboxCard`, `Toggle` (`role="switch"`), `TagInput` (Enter/vírgula
  adiciona, Backspace remove) e `Button`.
- **Sessão expirada:** redireciona para `/login`. Após o login, volta para a página pedida.

---

## 16. API REST

Base: `http://localhost:8080`. Todas as rotas exigem autenticação (sessão ou HTTP Basic), exceto
`/actuator/health`. Erros seguem o padrão **ProblemDetail** (`title`, `detail`, `status`):
- 400: validação, JSON inválido, enum desconhecido ou parâmetro ausente;
- 404: recurso não encontrado;
- 413: upload acima de 10 MB.

### 16.1 Vagas

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/jobs?visibility=VISIBLE\|ARCHIVED\|DISCARDED\|ALL` | Todas (paginado: `page`, `size`, `sort`) |
| GET | `/api/v1/jobs/recent?days=7&visibility=...` | Vistas nos últimos N dias (1–90) |
| GET | `/api/v1/jobs/search?q=java` | Busca no título/local (só visíveis) |
| GET | `/api/v1/jobs/{id}` | Detalhe |
| GET | `/api/v1/jobs/{id}/evaluation` | Avaliação atual completa (`MatchResult`) |
| GET | `/api/v1/jobs/{id}/matches` | Histórico de avaliações |
| GET | `/api/v1/jobs/{id}/versions` | Versões anteriores do anúncio |
| POST / DELETE | `/api/v1/jobs/{id}/favorite` | Favoritar / desfavoritar |
| POST / DELETE | `/api/v1/jobs/{id}/discard` | Descartar / restaurar |

Campos de `JobResponse`:
- **Identificação:** `id`, `company`, `title`.
- **Classificação:** `seniority`, `location`, `workMode`, `matchScore`, `devsecopsScore`, `careerTrack`,
  `opportunityType`.
- **Remuneração:** `salaryInfo`, `salaryMin`, `salaryMax`, `contractType`, `contractInfo`, `benefits`.
- **Links:** `applyUrl`, `sourceUrl`.
- **Estado:** `status`, `favorite`, `urgent`, `archived`, `discarded`, `hiddenReason`.
- **Datas:** `firstSeenAt`, `lastSeenAt`, `publishedAt`, `closedAt`.

### 16.2 Configurações e conta

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/v1/me` | Usuário autenticado (`id`, `email`, `displayName`, `role`) |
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
  "excludedCompanies": []
}
```

Validação:
- ao menos uma modalidade e uma área;
- ao menos um nível, ou "sem nível" ligado;
- `minScore` entre 0 e 100;
- até 30 cidades e até 100 termos/empresas;
- valores de enum desconhecidos geram 400.

### 16.3 Perfil e currículo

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

### 16.4 Candidaturas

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

### 16.5 Administração e observabilidade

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
- **Vagas:** `totalJobs` (visíveis), `newLast24h`, `highCompatibility` (score ≥ 80), `openJobs`, `closedJobs`,
  `archivedJobs`, `discardedJobs`.
- **Candidaturas:** `applicationsActive`, `applicationsSent`, `interviewsInProgress`.
- **Notificações:** `notificationsDelivered`, `notificationsPending`, `notificationsFailed`.

### 16.6 Exemplos (PowerShell)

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
aplicam só V2 e V3.

| Migração | Conteúdo |
|---|---|
| `V1__baseline.sql` | `companies`, `job_sources`, `collection_runs`, `jobs`, `notifications` |
| `V2__career_platform.sql` | Colunas de avaliação em `jobs`; `candidate_profiles`, `skills`, `work_experiences`, `resumes`, `job_posting_versions`, `job_matches`, `salary_estimates`, `salary_sources`, `applications`, `application_events`, `ai_analyses`, `audit_log` |
| `V3__users_and_settings.sql` | `app_users`, `user_settings`, `jobs.hidden_reason`, `user_id` em `candidate_profiles` e `applications` |

### Tabelas principais

| Tabela | Conteúdo-chave |
|---|---|
| `jobs` | Vaga: identificação e hashes; conteúdo; normalização (senioridade, modalidade); avaliação (`match_score`, `devsecops_score`, `career_track`, `opportunity_type`); salário (`salary_min/max`, `contract_type`); estado (`status`, `favorite`, `notified`, `urgent`, `archived`, `discarded`, `hidden_reason`); datas (`published_at`, `first_seen_at`, `last_seen_at`, `closed_at`) |
| `companies` | Nome, slug único, categoria (`BANK`, `FINTECH`, `TECH`, `AGGREGATOR`, `DISCOVERED`), prioridade (1 = alvo) |
| `job_sources` | Tipo, endpoint, configuração, intervalo, próxima execução, falhas, circuit breaker, `priority` |
| `collection_runs` | Execuções de coleta |
| `job_posting_versions` | Versões anteriores do anúncio |
| `job_matches` | Histórico de avaliações (versão do perfil e das regras, hash, JSON completo) |
| `notifications` | Outbox do Telegram (status, tentativas, próxima tentativa, erro) |
| `app_users` | Usuários (e-mail único, papel `OWNER`/`USER`) |
| `user_settings` | Configurações de vagas por usuário (listas em texto; versão) |
| `candidate_profiles`, `skills`, `work_experiences`, `resumes` | Perfil |
| `applications`, `application_events` | Candidaturas e linha do tempo |
| `audit_log` | Auditoria (perfil, currículo, candidaturas, descarte, configurações) |
| `ai_analyses` | Reservada para a camada de IA (cache por hash, tokens, versão do prompt) |
| `salary_estimates`, `salary_sources` | Reservadas para a estimativa salarial |

Não há chaves estrangeiras físicas. A integridade é garantida pela aplicação; a limpeza remove os registros
órfãos.

---

## 18. Rotinas de inicialização e agendadas

### 18.1 Startup (em ordem)

| Ordem | Rotina | O que faz |
|---|---|---|
| — | Flyway | Aplica migrações pendentes |
| 1 | `ProfileSeeder` | Cria o perfil inicial (só se não existir) |
| 2 | `JobInfoBackfill` | Extrai salário/contrato/benefícios de vagas antigas sem esses dados |
| 2 | `AccountBootstrap` | Garante o usuário dono e as configurações dele; vincula perfil e candidaturas sem dono |
| 3 | `DuplicateJobCleanup` | Remove duplicatas antigas |
| 4 | `RescoreRunner` | Reavaliação completa (senioridade, score, visibilidade, urgência) |
| 5 | `RetentionStartupRunner` | Limpeza por idade |
| último | `DataSeeder` | Cria/atualiza empresas e fontes; marca as prioritárias |
| após "ready" | `CollectionScheduler` | Varredura prioritária e depois fluxo normal |

### 18.2 Agendadas

| Rotina | Frequência | Função |
|---|---|---|
| `CollectionScheduler.schedulePendingSources` | 30 s | Coleta fontes vencidas (prioritárias primeiro) |
| `NotificationWorker.processQueue` | 15 min | Envia notificações pendentes |
| `JobRetentionService.purgeExpiredJobs` | 24 h | Limpeza por idade |
| `JobClosureService.closeStaleJobsPeriodically` | 6 h (1ª após 5 min) | Encerramento por inatividade |
| `ApplicationReminderWorker.sendDueReminders` | 1 h (1ª após 2 min) | Lembretes de candidatura |

As tarefas agendadas rodam em uma única thread do Spring, uma de cada vez. A reavaliação disparada por
mudança de perfil/configurações roda de forma assíncrona, depois do commit.

---

## 19. Segurança e privacidade

| Tema | Implementação |
|---|---|
| Autenticação | Login por formulário + HTTP Basic; um usuário em memória (BCrypt) definido por `ADMIN_USERNAME`/`ADMIN_PASSWORD`; senha aleatória se não configurada |
| Sessão | Cookie `HttpOnly`, `SameSite=Strict`. CSRF desligado; a proteção vem do `SameSite=Strict` (cookie não vai em requisições de outros sites) |
| Autorização | Toda rota autenticada, exceto `/actuator/health`, `/login`, `/error` |
| Segredos | Só em variáveis de ambiente/`.env` (no `.gitignore`); a chave de IA nunca é registrada em log |
| SSRF | `SafeHttpClient` aceita só http/https e bloqueia loopback, rede privada, link-local e endereço "qualquer" |
| Coleta responsável | Sem bypass de CAPTCHA/login; respeita `robots.txt` da Gupy; pausas entre páginas; circuit breaker; retry só em 408/429/5xx |
| Uploads | Até 10 MB; verificação de assinatura (PDF/DOCX); limite de 20 MB descompactado (zip bomb); texto até 200 mil caracteres; nome do arquivo sanitizado; PDF com senha recusado |
| Validação | Bean Validation em todos os DTOs; erros padronizados (ProblemDetail) |
| LGPD | Só o texto do currículo é guardado, e pode ser excluído; dados locais; auditoria das operações relevantes |
| Auditoria | `audit_log` (perfil, skills, experiências, currículo, candidaturas, descarte/restauração, configurações) |
| Conteúdo externo | Texto de vaga tratado como dado; nunca executado. Na IA: delimitado e com verificação de evidências (seção 23) |

**Pendências da especificação:**
- rate limiting;
- criptografia de dados sensíveis em repouso;
- SAST e análise de dependências em CI;
- scanning de imagens;
- secret scanning automatizado;
- multiusuário com login real.

---

## 20. Testes

### Backend (JUnit 5): 131 testes

| Suíte | Cobre |
|---|---|
| `ApiIntegrationTest` | API ponta a ponta com MockMvc, segurança e H2 em memória, sem rede: perfil, currículo, Kanban, descarte, avaliação, configurações (ocultar e devolver vagas, prévia, validação), `/me`, autenticação |
| `CollectionServiceIngestTest` | Ingestão com coletor falso: avaliação completa, versões, outra fonte não sobrescreve, encerramento por feed, feed vazio, inatividade |
| `JobPreferenceFilterTest` | Cada regra das configurações, 13 cenários de local/modalidade, afirmativas, combinações |
| `AffirmativeActionFilterTest` | Detecção de grupos, elegibilidade, frases genéricas que não excluem |
| `PrioritySearchMatcherTest` | URGÊNCIA: empresa, cargo de entrada, tecnologia, score mínimo |
| `MatchingServiceTest`, `ApplicationProfileScoringTest` | Score com perfil de teste e com o `application.yml` real |
| `GupyCollectorTest` | Parser do `__NEXT_DATA__`, paginação, formato antigo, conversão de endpoints |
| `JobRetentionQueryTest` | Limpeza por idade, favoritas, candidaturas, arquivamento |
| `JobNormalizerTest`, `JobInfoExtractorTest` | Senioridade (inclui Jovem Aprendiz), modalidade, salário/benefícios |

### Frontend (Vitest): 6 testes

`src/lib/settings.test.ts`: alternar itens, comparar configurações, validação e remoção da versão.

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
| Senha não funciona | `ADMIN_PASSWORD` não carregada | Rodar via `.\run.ps1`; ver a senha gerada no log |
| `/app` mostra 404 | Frontend não gerado | `cd frontend; npm.cmd install; npm.cmd run build` |
| `npm` bloqueado no PowerShell | Política de execução de scripts | Usar `npm.cmd` |
| Banco travado | Outra instância aberta | Fechar a instância (o H2 usa `AUTO_SERVER`, mas cópias de arquivo exigem a aplicação parada) |

Logs: console da aplicação. Mensagens úteis:
- `Coleta finalizada`
- `🚨 URGÊNCIA`
- `Reavaliação (...)`
- `Retenção:`
- `Encerramento:`
- `Contas:`

---

## 22. Limitações reais das fontes e dos dados salariais

- **LinkedIn:** não há API pública para busca de vagas. O sistema usa o endpoint *guest*, que limita volume
  (429), pode exigir verificação e pode mudar sem aviso. Só os primeiros resultados de cada busca são lidos.
- **Gupy:** a API JSON pública foi desativada; a página de busca funciona, mas depende do layout.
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
- usuários (`app_users`), com o **dono** criado a partir de `ADMIN_USERNAME`;
- `/api/v1/me`;
- **configurações por usuário**: a API sempre usa o usuário autenticado;
- perfil e candidaturas com `user_id` (dono);
- arquitetura com regras puras (`JobPreferenceFilter`) e avaliação separada da coleta.

**Ainda de um usuário só:**
- **Login:** um único usuário em memória; falta cadastro e login com usuários no banco.
- **Visibilidade das vagas:** calculada com as configurações do **dono**. No multiusuário, o estado por usuário
  (oculta, favorita, descartada, notificada, avaliação) precisa sair da tabela `jobs` para uma tabela por
  usuário, ex.: `user_job_states` ou `job_matches` por usuário.
- **Consultas:** listagens de perfil e candidaturas ainda não filtram por `user_id`.
- **Notificações:** precisam de canal por usuário (Telegram/e-mail).

---

## 25. Roadmap

| Fase | Item | Estado |
|---|---|---|
| 1 | Telas React: lista de vagas, detalhe ("por que esta vaga"), perfil e currículo | ⏳ |
| 1 | Camada de IA: análise estruturada da vaga | 🟡 em construção |
| 2 | Estimativa salarial (faixas conservadora/provável/otimista, confiança, fontes) | ⏳ |
| 2 | Avaliação estratégica de empresas | ⏳ |
| 2 | Comparação de oportunidades | ⏳ |
| 3 | Tela Kanban, e-mail, integração com calendário | ⏳ |
| 3 | Currículo × vaga, preparação para entrevistas | ⏳ |
| 4 | Assistente conversacional, personalização por feedback | ⏳ |
| Infra | Docker/Compose, CI/CD (GitHub Actions), SAST, scanning, PostgreSQL como padrão | ⏳ |
| SaaS | Login multiusuário e estado de vaga por usuário | ⏳ |
| Fontes | SmartRecruiters; provedores autorizados para Indeed/Glassdoor | ⏳ |

---

## 26. Histórico de mudanças

| Commit | Data | Mudança |
|---|---|---|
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
| **Dono (OWNER)** | Usuário principal da instância; as rotinas de fundo usam as configurações dele |
| **Outbox** | Fila de notificações gravada no banco antes do envio |
| **Incerteza** | Informação ausente registrada explicitamente, nunca suposta |
