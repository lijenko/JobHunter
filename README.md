# HeadHunter AI (Job Hunter)

> Headhunter pessoal: coleta vagas de tecnologia em várias fontes, avalia a compatibilidade com o seu perfil e
> com o objetivo de carreira (evolução para **DevSecOps**), esconde o que não interessa, avisa no Telegram o que
> interessa e acompanha suas candidaturas.

📘 **Documentação completa:** [`HeadHunter AI.md`](HeadHunter%20AI.md) (arquitetura, regras do score, filtros,
API, modelo de dados, segurança, operação e roadmap). Especificação original: [`job-hunter-app-spec.md`](job-hunter-app-spec.md).

---

## ✨ O que ele faz

| Funcionalidade | Resumo |
|---|---|
| **Coleta automática** | Cerca de 100 buscas/quadros: LinkedIn, Gupy, Greenhouse, Lever, Workday, Vagas.com, InfoJobs, oTrainee — cada fonte a cada 15 min |
| **Deduplicação** | Mesma vaga em várias fontes vira uma só; empresas canonicalizadas ("Santander Brasil" = "Santander") |
| **Score explicável (0–100)** | 6 critérios com pesos configuráveis (técnica 30, carreira 25, senioridade 15, remuneração 15, empresa 10, local 5), evidências, competências atendidas/ausentes, riscos e incertezas |
| **Score DevSecOps (0–100)** | Quanto a vaga aproxima de DevOps/SRE/Platform/Cloud/AppSec; vagas operacionais valem metade |
| **Configurações de vagas** | Tela `/app/#/settings`: nível, modalidade, cidades (com Grande SP), remoto Brasil/exterior, vagas afirmativas por grupo, áreas, operacionais, score mínimo, termos e empresas excluídos — com prévia ao vivo |
| **Ocultar e devolver** | Vaga fora das regras fica oculta com o motivo e volta sozinha se as regras mudarem |
| **Telegram** | Alertas sem repetição (nem entre fontes); **🚨 URGÊNCIA** para vagas de entrada de tecnologia em empresas-alvo |
| **Histórico** | Versões do anúncio, histórico de avaliações, vagas encerradas/republicadas |
| **Perfil e currículo** | Skills com nível de domínio, importação de PDF/DOCX/TXT com sugestões (API) |
| **Kanban de candidaturas** | Etapas, notas, linha do tempo e lembretes no Telegram (API + botão no painel). Nunca se candidata por você |

---

## 🚀 Como executar

Requisitos: **Java 21**; **Node.js 20.19+/22.12+** para a tela de Configurações (opcional). O Maven fica em `.tools/`.

```powershell
Copy-Item .env.example .env   # preencha ADMIN_USERNAME, ADMIN_PASSWORD, TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID
.\run.ps1                     # carrega o .env, gera o frontend e sobe o backend
```

| Endereço | O quê |
|---|---|
| `http://localhost:8080/` | Painel de vagas (login com `ADMIN_USERNAME` / `ADMIN_PASSWORD`) |
| `http://localhost:8080/app/#/settings` | Configurações de vagas (React) |
| `http://localhost:8080/api/v1/...` | API REST (sessão ou HTTP Basic) |
| `http://localhost:8080/h2-console` | Banco H2 (`jdbc:h2:file:./data/jobhunter`, usuário `sa`) |

> Sem `ADMIN_PASSWORD`, uma senha aleatória é gerada a cada execução e aparece no log. Nunca versione o `.env`.

### Telegram

No `.env`: `TELEGRAM_BOT_TOKEN` (BotFather) e `TELEGRAM_CHAT_ID`. Vagas **visíveis** pelas suas configurações,
com score ≥ 60 e publicadas nos últimos 14 dias chegam a cada 15 min (urgentes, na hora no startup).

---

## 🏛️ Arquitetura (resumo)

Monólito modular **Java 21 + Spring Boot 3.3** + frontend **React 19 + TypeScript + Tailwind 4 (Vite)**.

```
Fontes ──► collection ──► job (normalização, dedup, versões, encerramento)
                               │
                               ▼
               matching (score, trilha, DevSecOps, urgência) ◄── profile
                               │
                               ▼
               preferences (regras do usuário: oculta/mostra) ◄── account (usuários)
                               │
              ┌────────────────┴───────────────┐
              ▼                                ▼
   notification (Telegram)          tracking (candidaturas/Kanban)

Banco: H2 em arquivo (padrão) ou PostgreSQL (perfil `postgres`), schema versionado pelo Flyway (V1–V3).
```

Detalhes de cada módulo, regras e rotinas: [`HeadHunter AI.md`](HeadHunter%20AI.md), seções 3 a 18.

---

## 📡 API (principais rotas)

| Recurso | Rotas |
|---|---|
| Vagas | `GET /api/v1/jobs`, `/jobs/recent?days=7`, `/jobs/search?q=`, `/jobs/{id}`, `/jobs/{id}/evaluation`, `/matches`, `/versions`; `POST/DELETE /jobs/{id}/favorite`, `/discard`; filtro `visibility=VISIBLE\|ARCHIVED\|DISCARDED\|ALL` |
| Configurações | `GET/PUT /api/v1/settings`, `POST /settings/preview`, `GET /settings/options`, `GET /api/v1/me` |
| Perfil | `GET/PUT /api/v1/profile`, `/profile/skills[/bulk\|/{id}]`, `/profile/experiences[/{id}]`, `POST /profile/resumes` (multipart), `GET/DELETE /profile/resumes/{id}`, `POST /profile/reevaluate` |
| Candidaturas | `GET /api/v1/applications`, `/board`, `/statuses`; `POST /applications`, `/applications/from-job/{jobId}`; `GET/PUT/DELETE /applications/{id}`; `POST /{id}/status`, `/{id}/notes`; `GET /{id}/events` |
| Administração | `GET /api/v1/companies`, `POST /admin/companies`, `GET/POST /admin/sources`, `POST /admin/sources/{id}/collect`, `GET /admin/sources/{id}/runs`, `GET/POST /admin/jobs/purge`, `GET /api/v1/stats`, `/actuator/health` |

Referência completa com campos, validações e exemplos: [`HeadHunter AI.md`](HeadHunter%20AI.md#16-api-rest).

---

## 🧪 Testes

```powershell
cd backend;  ..\.tools\apache-maven-3.9.9\bin\mvn.cmd test    # 131 testes (JUnit, MockMvc, H2 em memória, sem rede)
cd frontend; npm.cmd run typecheck; npm.cmd test              # tipos + Vitest
```

---

## 🗺️ Estado e próximos passos

- ✅ Coleta multi-fonte, dedup, versões, encerramento, score v2, DevSecOps, URGÊNCIA, Telegram
- ✅ Configurações por usuário (base para SaaS) com tela React e prévia
- ✅ APIs de perfil/currículo, Kanban e histórico
- 🟡 Camada de IA (OpenAI) — em construção
- ⏳ Telas React de vagas, detalhe, perfil e Kanban · estimativa salarial · e-mail · Docker/CI · multiusuário completo

Roadmap detalhado: [`HeadHunter AI.md`](HeadHunter%20AI.md#25-roadmap).

## 📁 Stack

Java 21 · Spring Boot 3.3 (Web, Data JPA, Security, Validation, Actuator) · Flyway · H2/PostgreSQL · Jsoup ·
PDFBox · React 19 · TypeScript 5.9 · Vite 8 · Tailwind CSS 4 · JUnit 5 · Vitest · Maven