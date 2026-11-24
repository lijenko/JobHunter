# HeadHunter AI (Job Hunter)

> Headhunter pessoal (e base de um SaaS): coleta vagas de tecnologia em várias fontes, avalia a compatibilidade
> com o perfil e o objetivo de carreira de **cada usuário** (ex.: evolução para **DevSecOps**), mostra um radar
> diário das melhores vagas, avisa no Telegram e acompanha as candidaturas.

📘 **Documentação completa:** [`HeadHunter AI.md`](HeadHunter%20AI.md) (arquitetura, regras do score, filtros,
API, modelo de dados, segurança, operação e roadmap). Plano de evolução: [`Plano_Evolucao_HeadHunter_AI_SaaS.md`](Plano_Evolucao_HeadHunter_AI_SaaS.md).

---

## ✨ O que ele faz

| Funcionalidade | Resumo |
|---|---|
| **Coleta automática** | Cerca de 100 buscas/quadros: LinkedIn, Gupy, Greenhouse, Lever, Workday, Vagas.com, InfoJobs, oTrainee — cada fonte a cada 15 min. Vagas são globais; a avaliação é por usuário |
| **Multiusuário** | Cadastro e login (e-mail + senha, Google opcional), perfil, regras, favoritos, descartes, candidaturas e notificações separados por conta |
| **Meu radar** | As 10 melhores vagas para você: coletadas hoje, publicadas hoje ou da semana; esconde as que você já abriu |
| **Score explicável (0–100)** | 6 critérios com pesos (técnica 30, carreira 25, senioridade 15, remuneração 15, empresa 10, local 5), evidências, competências atendidas/ausentes, riscos e incertezas — tela "Por que esta vaga?" |
| **Score DevSecOps (0–100)** | Quanto a vaga aproxima de DevOps/SRE/Platform/Cloud/AppSec; vagas operacionais (suporte, help desk) valem metade |
| **Configurações de vagas** | Nível, modalidade, cidades (com Grande SP), remoto Brasil/exterior, vagas afirmativas (com consentimento — LGPD), áreas, operacionais, score mínimo, termos e empresas excluídos — com prévia ao vivo |
| **Telegram** | Alertas por usuário sem repetição (nem entre fontes); **🚨 URGÊNCIA** para vagas de entrada em empresas-alvo; **resumo diário** no horário escolhido (Telegram ou e-mail) |
| **IA (opcional, OpenAI)** | Lê cada vaga uma vez e corrige área, nível real, suporte × engenharia, bolsa de pesquisa e vaga afirmativa na nota; sugere o perfil a partir do currículo (só com evidência literal, você confirma); requisitos lidos pesam na compatibilidade técnica; alertas esperam a leitura (até 15 min). Cache, orçamento diário de tokens e volta às regras sem chave |
| **Feedback e qualidade** | 👍/👎 com motivo em cada vaga, métricas do ranking (Precision@5/10/20) e **aprendizado**: padrões repetidos (2+ sinais) ajustam a nota entre −15 e +8, com o motivo visível; a vaga rotulada não influencia a própria nota |
| **Estimativa salarial** | Vaga sem salário divulgado recebe faixa de mercado, faixa mais provável, pretensão sugerida e confiança, calculadas com vagas comparáveis que divulgaram salário (mesmo nível e área; senão mesmo nível em tecnologia), com as fontes listadas. Sem 3 amostras: "estimativa indisponível". Aparece no alerta, no resumo, nas listas e no detalhe |
| **Perfil e currículo** | Tela de perfil: currículo PDF/DOCX/TXT com tecnologias detectadas (só entram as que você confirmar), skills com nível, experiências |
| **Kanban de candidaturas** | Tela com arrastar e soltar, próximo passo com lembrete, notas, histórico. Nunca se candidata por você |
| **LGPD** | Termos de uso e política de privacidade com aceite por versão, consentimento para dado sensível, exportar todos os dados da conta e excluir a conta (tela Minha conta) |

---

## 🚀 Como executar

Requisitos: **Java 21**; **Node.js 20.19+/22.12+** para o app React (opcional). O Maven fica em `.tools/`.

```powershell
Copy-Item .env.example .env   # preencha ADMIN_USERNAME, ADMIN_PASSWORD, TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID
.\run.ps1                     # carrega o .env, gera o frontend e sobe o backend
```

> Se o Windows bloquear scripts: `powershell -ExecutionPolicy Bypass -File .\run.ps1`

| Endereço | O quê |
|---|---|
| `http://localhost:8080/app/#/login` | Login / cadastro (o dono entra com `ADMIN_USERNAME` / `ADMIN_PASSWORD`) |
| `http://localhost:8080/app/#/radar` | Meu radar, vagas, detalhe, candidaturas, perfil, configurações e minha conta (React) |
| `http://localhost:8080/` | Painel clássico (métricas de qualidade, administração) |
| `http://localhost:8080/api/v1/...` | API REST (sessão + token CSRF, ou HTTP Basic) |

> Sem `ADMIN_PASSWORD`, uma senha aleatória é gerada a cada execução e aparece no log. Nunca versione o `.env`.

### PostgreSQL (recomendado) e migração do H2

Sem `DB_URL` o app usa o H2 local (`backend\data\jobhunter.mv.db`). Para usar PostgreSQL:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-postgres.ps1   # pede a senha do usuário postgres; grava DB_* no .env
powershell -ExecutionPolicy Bypass -File .\run.ps1 -MigrateFromH2       # uma vez: copia os dados do H2 e sobe
```

A importação lê de uma **cópia** do H2 (guardada em `backend\data\backup\`), roda numa transação única, confere a
contagem de cada tabela e não faz nada se o PostgreSQL já tiver dados (use `-Overwrite` para substituir).
Depois disso, basta `.\run.ps1`.

### Docker (app + PostgreSQL)

```powershell
# no .env: DB_PASSWORD (vira a senha do Postgres), ADMIN_*, TELEGRAM_*, MAIL_*...
docker compose up -d --build        # http://localhost:8080/app/#/login
```

A imagem (multi-stage: Node 22 → Maven/JDK 21 → JRE 21 Alpine, usuário sem privilégios, healthcheck em
`/actuator/health`) serve o frontend e o backend. Para importar um H2 antigo uma vez: deixe o arquivo em
`backend\data\jobhunter.mv.db` e rode com `MIGRATE_FROM_H2=/app/data/jobhunter.mv.db`.

CI (GitHub Actions): testes do backend e do frontend, build, `npm audit`, build da imagem com varredura Trivy e
varredura de segredos (gitleaks); Dependabot para Maven, npm, Actions e Docker.
### Telegram

No `.env`: `TELEGRAM_BOT_TOKEN` (BotFather) e `TELEGRAM_CHAT_ID` (chat do dono). Cada usuário informa o próprio chat
em Configurações. Vagas **visíveis** pelas regras do usuário, com score ≥ 60 e publicadas nos últimos 14 dias geram
alerta; o resumo diário traz as 5 melhores vagas novas que ele ainda não abriu.

### Outras variáveis

`APP_BASE_URL`, `AUTH_REGISTRATION_ENABLED`, `AUTH_INVITE_CODE` (cadastro só com convite), `MAIL_HOST`/`MAIL_PORT`/`
MAIL_USERNAME`/`MAIL_PASSWORD`/`MAIL_FROM` (e-mail transacional: redefinição de senha e resumo diário de quem não usa Telegram), `AI_ENABLED`/`AI_API_KEY`/`AI_MODEL`/`AI_DAILY_TOKEN_BUDGET` (IA), `APP_OPERATOR_NAME`/`APP_CONTACT_EMAIL` (operador e contato do titular nos termos),
`AUTH_LOG_RESET_LINKS` (sem e-mail: link de redefinição no log, só em desenvolvimento), `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET`
(login com Google). Veja [`.env.example`](.env.example).

---

## 🏛️ Arquitetura (resumo)

Monólito modular **Java 21 + Spring Boot 3.3** + frontend **React 19 + TypeScript + Tailwind 4 (Vite)**.

```
Fontes ──► collection ──► job (vagas GLOBAIS: normalização, dedup, versões, encerramento)
                               │
                               ▼
               matching (análise global: trilha, senioridade, salário, DevSecOps)
                               │
                               ▼
     personalization (POR USUÁRIO: pré-filtro → score com o perfil dele → regras dele)
        ◄── profile · preferences · account/auth
                               │
        ┌──────────────┬───────┴────────┬──────────────┐
        ▼              ▼                ▼              ▼
  notification     tracking         feedback      API + React
  (alertas,        (Kanban)         (👍/👎 e       (radar, detalhe,
   resumo diário)                    métricas)     perfil, config.)

Banco: PostgreSQL (perfil `postgres`) ou H2 em arquivo; schema versionado pelo Flyway (V1–V6).
```

Detalhes de cada módulo, regras e rotinas: [`HeadHunter AI.md`](HeadHunter%20AI.md), seções 3 a 18.

---

## 📡 API (principais rotas)

| Recurso | Rotas |
|---|---|
| Autenticação | `POST /login` (form `username`/`password`), `POST /logout`, `GET /api/v1/auth/providers`, `/auth/csrf`, `POST /auth/register`, `/auth/password/forgot`, `/auth/password/reset`, `GET /api/v1/me`, `POST /me/password`, `GET /me/export`, `DELETE /me`, `POST /me/terms` |
| Radar e vagas | `GET /api/v1/jobs/radar?window=COLLECTED_TODAY\|PUBLISHED_TODAY\|WEEK&unseenOnly=`, `GET /jobs`, `/jobs/recent?days=7`, `/jobs/search?q=`, `/jobs/{id}`, `/jobs/{id}/detail`, `/evaluation`, `/matches`, `/versions`; `POST/DELETE /jobs/{id}/favorite`, `/discard`; `POST /jobs/{id}/seen`, `/apply-click`; filtro `visibility=VISIBLE\|ARCHIVED\|DISCARDED\|ALL` |
| Feedback | `PUT/DELETE /api/v1/jobs/{id}/feedback`, `GET /api/v1/feedback`, `/feedback/labels?jobIds=`, `/feedback/reasons`, `/feedback/quality` |
| Configurações | `GET/PUT /api/v1/settings` (regras, consentimento, Telegram, notificações, resumo diário), `POST /settings/preview`, `GET /settings/options` |
| Perfil | `GET/PUT /api/v1/profile`, `/profile/skills[/bulk\|/{id}]`, `/profile/experiences[/{id}]`, `POST /profile/resumes` (multipart), `GET/DELETE /profile/resumes/{id}`, `POST /profile/reevaluate` |
| Candidaturas | `GET /api/v1/applications`, `/board`, `/statuses`; `POST /applications`, `/applications/from-job/{jobId}`; `GET/PUT/DELETE /applications/{id}`; `POST /{id}/status`, `/{id}/notes`; `GET /{id}/events` |
| Administração (OWNER) | `GET /api/v1/companies`, `POST /admin/companies`, `GET/POST /admin/sources`, `POST /admin/sources/{id}/collect`, `GET /admin/sources/{id}/runs`, `GET/POST /admin/jobs/purge`, `GET /api/v1/stats`, `/actuator/health` |

Referência completa com campos, validações e exemplos: [`HeadHunter AI.md`](HeadHunter%20AI.md#16-api-rest).

---

## 🧪 Testes

```powershell
cd backend;  ..\.tools\apache-maven-3.9.9\bin\mvn.cmd test    # 209 testes (JUnit, MockMvc, H2 em memória, sem rede)
cd frontend; npm.cmd run typecheck; npm.cmd test              # tipos + 24 testes Vitest
```

Inclui isolamento entre contas (`MultiUserIsolationTest`), login/CSRF/limite de tentativas (`AuthIntegrationTest`),
radar e resumo diário (`RadarAndDigestTest`), exportação/exclusão de conta (`AccountDataTest`) e a importação H2 → PostgreSQL (`H2DataImporterTest`).

---

## 🗺️ Estado e próximos passos

- ✅ Coleta multi-fonte, dedup, versões, encerramento, score 2.1, DevSecOps, URGÊNCIA, Telegram
- ✅ Multiusuário: vagas globais + avaliação/estado por usuário, isolamento, consentimento LGPD
- ✅ Login real (senha com BCrypt, Google opcional, CSRF, limite de tentativas), cadastro com convite opcional
- ✅ PostgreSQL com importação do H2
- ✅ App React: radar, vagas, detalhe "Por que esta vaga?", perfil/currículo, configurações; resumo diário
- ✅ Feedback 👍/👎 e métricas de qualidade do ranking
- ✅ Kanban no React; exportar e excluir conta (LGPD)
- ✅ Camada de IA: leitura de vagas e de currículo (OpenAI ou compatível), com cache, orçamento diário e custo visível em Minha conta
- ✅ E-mail transacional por SMTP (redefinição de senha; resumo diário para quem não usa Telegram)
- ✅ Termos de uso e política de privacidade (modelo: revisar com assessoria jurídica antes de abrir ao público), aceite por versão
- ✅ Docker (imagem + compose com PostgreSQL) e CI no GitHub Actions
- ⏳ Cobrança

Roadmap detalhado: [`HeadHunter AI.md`](HeadHunter%20AI.md#25-roadmap).

## 📁 Stack

Java 21 · Spring Boot 3.3 (Web, Data JPA, Security, OAuth2 Client, Validation, Actuator) · Flyway · PostgreSQL/H2 ·
Jsoup · PDFBox · React 19 · TypeScript 5.9 · Vite 8 · Tailwind CSS 4 · JUnit 5 · Vitest · Maven