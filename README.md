# Job Hunter — Monitor Inteligente de Vagas em Tecnologia

> Monitora automaticamente o mercado de vagas tech (empresas + agregadores), normaliza e deduplica anúncios, calcula score de compatibilidade com o seu perfil e envia alertas no Telegram — sem nunca repetir uma notificação.

Baseado na especificação completa em [`job-hunter-app-spec.md`](job-hunter-app-spec.md).

---

## ✨ O que ele faz

| Funcionalidade | Como funciona |
|---|---|
| **Coleta em vários lugares** | Greenhouse, Lever, **Gupy**, **LinkedIn**, **Vagas.com**, **Workday** (Santander), **InfoJobs**, **oTrainee** |
| **Foco em banco/fintech** | Empresas como Santander, Itaú, Nubank, C6, BTG, PicPay etc. ganham **+10 no score** |
| **Visão Web local** | `http://localhost:8080` — todas as vagas (inclusive score baixo) com filtros por busca, score, nível, modalidade, **país**, **empresa (com contagem)**, salário e favoritas |
| **Notificação geográfica** | Telegram só notifica vagas **remotas** ou **Brasil/São Paulo** (híbrido/presencial) |
| **Data de publicação** | Exibida na web (🗓) e no Telegram; vagas com mais de 7 dias não são notificadas (inclusive Workday "Posted 30+ Days Ago") |
| **Dedup entre fontes com alias de empresa** | "Santander", "Santander Brasil" e "Santander Digital Services" são a mesma empresa — mesma vaga em Workday e LinkedIn notifica **1x** |
| **Login** | Usuário único local: `lijenko@admin.com` — protege a web e a API |
| **Busca por palavra-chave** | "desenvolvedor júnior", "java", "qa junior", "trainee tecnologia", "fintech" etc. |
| **Vagas dos últimos 7 dias** | Visão inicial da web e `GET /api/v1/jobs/recent` |
| **Tempo real** | Scheduler coleta cada fonte a cada 15 min (com jitter anti-bloqueio) |
| **Notificações a cada 15 min** | Worker envia ao Telegram apenas vagas **ainda não notificadas** |
| **Sem repetição (mesmo entre fontes)** | Se a mesma vaga aparecer no LinkedIn **e** no Workday, notifica **1x** (dedup por empresa + título normalizado) |
| **Níveis I/II/III** | Numerais romanos entendidos: I = júnior, II = pleno, **III/IV = senior (penalizado)** |
| **Score 0–100** | Senioridade, cargo, tecnologias, localização, empresa prioritária, recência e salário divulgado — com penalidades para senior/staff/**estágio** |
| **Salário, contrato e benefícios** | Extraídos automaticamente da descrição (ex.: "R$ 3.500,00", "programa de 24 meses", "VR, Plano de Saúde, Gympass") — visíveis na API e no Telegram |
| **Sem estágio** | Vagas INTERN são penalizadas no score e bloqueadas na notificação |

---

## 🏛️ Arquitetura

Monólito modular em **Java 21 + Spring Boot 3**, seguindo Clean Architecture e Ports & Adapters.

### Fluxo principal

```
Scheduler (30s) ──► busca fontes com next_run_at vencido
                          │
                          ▼
              CollectorFactory (Factory Pattern)
                          │ seleciona por SourceType
        ┌────────┬────────┼────────┬──────────┐
        ▼        ▼        ▼        ▼          ▼
   Greenhouse  Lever    Gupy   LinkedIn   Vagas.com     (Strategy Pattern)
        └────────┴────────┴────────┴──────────┘
                          │  ExternalJob[]
                          ▼
                     Normalizer ──► título, senioridade, modalidade
                          │
                          ▼
                   Deduplicação ──► source+externalId → identity hash (SHA-256)
                     │        │
              já existe    vaga nova
                     │        │
              atualiza    MatchingService ──► score 0-100
              lastSeen        │
                              ▼  score ≥ 65, não-estágio, ≤ 7 dias
                    Fila de notificações (outbox)
                              │
                              ▼  a cada 15 min
                    NotificationWorker ──► Telegram
                       (retry: 30s → 2min → 10min → 1h)
```

### Módulos (Clean Architecture)

```
com.jobhunter
├── company/          Empresas monitoradas (inclui empresas descobertas via agregadores)
│   ├── domain/         Company
│   ├── infrastructure/ CompanyRepository
│   └── presentation/   CompanyController
├── source/           Fontes de coleta com circuit breaker e agendamento individual
│   ├── domain/         JobSource, SourceType
│   ├── infrastructure/ JobSourceRepository
│   └── presentation/   SourceAdminController (coleta manual, execuções)
├── collection/       Orquestração da coleta
│   ├── domain/         ExternalJob, CollectionResult, CollectionRun
│   ├── application/    JobCollector (porta), CollectorFactory, CollectionService
│   └── infrastructure/
│       ├── collector/    greenhouse/ lever/ gupy/ linkedin/ vagascom/
│       └── scheduler/    CollectionScheduler
├── job/              Vagas normalizadas
│   ├── domain/         Job, JobStatus, Seniority, WorkMode
│   ├── application/    JobNormalizer
│   ├── infrastructure/ JobRepository
│   └── presentation/   JobController (/recent, /search, favoritos)
├── matching/         Score de compatibilidade
│   └── application/    MatchingService, MatchProfileProperties
├── notification/     Entrega confiável
│   ├── domain/         Notification (retry/backoff), NotificationStatus
│   ├── application/    NotificationWorker, NotificationTemplates
│   └── infrastructure/ NotificationRepository, telegram/TelegramClient
└── shared/           Infraestrutura transversal
    ├── config/         DataSeeder (seed idempotente)
    ├── http/           SafeHttpClient (anti-SSRF, retry, timeout)
    ├── exception/      ProblemDetail handler
    ├── observability/  StatsController
    └── util/           HashUtil (SHA-256)
```

### Padrões aplicados

- **Strategy** — cada coletor implementa `JobCollector` e conhece uma única plataforma
- **Factory** — `CollectorFactory` seleciona o coletor pelo `SourceType`
- **Adapter** — coletores convertem payloads externos para o modelo `ExternalJob`
- **Repository** — persistência abstraída via Spring Data
- **Outbox** — notificação criada na mesma transação da vaga; worker entrega depois
- **Circuit Breaker** — 5 falhas consecutivas pausam a fonte por 30 min
- **Retry com backoff** — HTTP (3x com backoff progressivo) e notificações (30s → 2min → 10min → 1h)

### Confiabilidade da coleta

| Mecanismo | Detalhe |
|---|---|
| Rate limit natural | 1 requisição por fonte por ciclo (15 min) |
| Jitter | Até 90s de variação aleatória no agendamento |
| Timeout | 10s conexão, 20s resposta |
| Anti-SSRF | Apenas HTTP/HTTPS; bloqueia localhost, IPs privados e link-local |
| Resposta máxima | 5 MB |
| Isolamento de falhas | Erro em uma fonte não afeta as demais |

### Anti-duplicação (zero notificação repetida)

1. **`source_id + external_id`** — id nativo da plataforma
2. **Identity hash** — `SHA-256(empresa|título-normalizado|local|externalId)` — pega a mesma vaga vinda de fontes diferentes
3. **Content hash** — detecta alterações no conteúdo sem recriar a vaga
4. **Flag `notified`** — vaga notificada nunca gera nova notificação
5. **Status `DELIVERED`** — worker só processa `PENDING`/`RETRYING`

---

## 🚀 Como executar (local)

Pré-requisito: **Java 21** (Maven baixado automaticamente em `.tools/`).

**Sempre que abrir o projeto, basta rodar um único comando na raiz:**

```powershell
.\run.ps1
```

Ele carrega o `.env` (Telegram) e sobe o backend. Pronto — coleta, score e notificações rodam sozinhos.

### Acesso Web

Abra **`http://localhost:8080`** no navegador e faça login:

| Campo | Valor |
|---|---|
| Usuário | `lijenko@admin.com` |
| Senha | `admin45069142@` |

O dashboard mostra **todas** as vagas dos últimos 7/30/90 dias — inclusive as com score baixo — com filtros por texto, score mínimo, nível, modalidade, salário informado e favoritas. Atualiza sozinho a cada 2 min.

- API: `http://localhost:8080/api/v1/...` (aceita Basic Auth com o mesmo usuário)
- Console H2: `http://localhost:8080/h2-console` (JDBC: `jdbc:h2:file:./data/jobhunter`, user `sa`)
- Primeira coleta: ~10s após o start; depois a cada 15 min por fonte
- Para parar: `Ctrl+C` no terminal (ou feche-o)

### Configurar Telegram

Copie `.env.example` → `.env`:

```
TELEGRAM_BOT_TOKEN=token-do-botfather
TELEGRAM_CHAT_ID=seu-chat-id
```

Vagas com **score ≥ 65** (configurável) chegam no seu chat a cada ciclo de 15 min.

---

## 🔍 Fontes monitoradas (seed inicial)

### Empresas com página de carreira estruturada
| Empresa | Plataforma |
|---|---|
| **Santander** | Workday (buscas: tecnologia, desenvolvedor) |
| **Citibank Brasil** | Workday (brazil technology) |
| Nubank | Greenhouse |
| QuintoAndar | Greenhouse |
| Wellhub (Gympass) | Greenhouse |
| CloudWalk | Lever |

### Top 10 bancos + fintechs monitorados (prioridade 1)
Todos com buscas dedicadas no Gupy (por empresa) e LinkedIn (últimos 7 dias), além das buscas de trainee (`trainee itau`, `trainee bradesco`, `trainee banco`...):

**Itaú Unibanco · Bradesco · Santander · Banco do Brasil · Caixa · BTG Pactual · Banco Safra · Sicredi · Sicoob · Citibank** — e os digitais **Nubank · C6 Bank · Banco Inter · XP Inc. · PicPay · PagBank**

> Trainee em banco/fintech tem trilha tech presumida no score (+10) mesmo quando o snippet da vaga não menciona tecnologia — programas de bancão sempre incluem trilhas de tecnologia/dados/riscos/produtos digitais.

### Agregadores (mercado inteiro, por palavra-chave)
| Fonte | Buscas |
|---|---|
| **Gupy** | desenvolvedor júnior, backend, trainee tecnologia, software engineer, devops, java, qa junior, analista de tecnologia junior |
| **LinkedIn** | desenvolvedor júnior, software engineer junior, trainee tecnologia, java junior, fintech desenvolvedor, banco tecnologia junior (Brasil, últimos 7 dias) |
| **Vagas.com** | desenvolvedor júnior, trainee ti |
| **InfoJobs** | desenvolvedor júnior, trainee tecnologia |
| **oTrainee** | vagas de trainee |

> ⚠️ **LinkedIn**: a coleta usa o endpoint público de busca (sem login), de forma conservadora (1 página por consulta, a cada 15 min, com user-agent e rate limit). O LinkedIn pode limitar esse acesso a qualquer momento — o circuit breaker pausa a fonte automaticamente se isso ocorrer, sem afetar as demais.

Para adicionar novas buscas ou empresas, use a API admin (abaixo) — nenhum código precisa mudar.

---

## 📡 API

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/api/v1/jobs/recent?days=7` | **Vagas dos últimos 7 dias** (visão inicial) |
| GET | `/api/v1/jobs` | Todas as vagas (paginado, mais recentes primeiro) |
| | `?visibility=VISIBLE\|ARCHIVED\|DISCARDED\|ALL` | Filtro das duas listagens acima (padrão: só visíveis) |
| GET | `/api/v1/jobs/search?q=java` | Busca textual (só vagas visíveis) |
| GET | `/api/v1/jobs/{id}` | Detalhe (score, DevSecOps, trilha, faixa salarial, status/encerramento) |
| GET | `/api/v1/jobs/{id}/evaluation` | **Por que esta vaga?** Critérios, evidências, skills atendidas/ausentes, riscos e incertezas |
| GET | `/api/v1/jobs/{id}/matches` | Histórico de avaliações (muda com perfil, regras ou conteúdo da vaga) |
| GET | `/api/v1/jobs/{id}/versions` | Versões anteriores do anúncio (quando a fonte o alterou) |
| POST / DELETE | `/api/v1/jobs/{id}/favorite` | Favoritar / desfavoritar |
| POST / DELETE | `/api/v1/jobs/{id}/discard` | Descartar / restaurar |
| GET / PUT | `/api/v1/profile` | Perfil do candidato (alterações reavaliam todas as vagas) |
| POST | `/api/v1/profile/skills` · `/skills/bulk` | Adicionar skill(s) (`EXPERIENCED`, `FAMILIAR`, `LEARNING`) |
| PUT / DELETE | `/api/v1/profile/skills/{id}` | Editar / remover skill |
| POST / PUT / DELETE | `/api/v1/profile/experiences[/{id}]` | Experiências profissionais |
| POST | `/api/v1/profile/resumes` (multipart `file`) | Importa currículo PDF/DOCX/TXT e sugere skills (não altera o perfil) |
| GET / DELETE | `/api/v1/profile/resumes/{id}` | Texto extraído / excluir currículo (LGPD) |
| POST | `/api/v1/profile/reevaluate` | Reavalia todas as vagas agora |
| GET | `/api/v1/applications` · `/board` · `/statuses` | Candidaturas, quadro Kanban por etapa, etapas disponíveis |
| POST | `/api/v1/applications/from-job/{jobId}` | Registra candidatura de uma vaga coletada (idempotente) |
| POST | `/api/v1/applications` | Registra candidatura manual (vaga não coletada) |
| GET / PUT / DELETE | `/api/v1/applications/{id}` | Detalhe / editar (recrutador, próxima etapa, salário, feedback) / excluir |
| POST | `/api/v1/applications/{id}/status` | Move no Kanban (`{"status":"APPLIED","note":"..."}`) |
| POST / GET | `/api/v1/applications/{id}/notes` · `/events` | Notas / linha do tempo |
| GET | `/api/v1/companies` | Empresas, paginado (inclui descobertas via agregadores) |
| POST | `/api/v1/admin/companies` | Cadastrar empresa |
| GET / POST | `/api/v1/admin/sources` | Listar / cadastrar fontes |
| POST | `/api/v1/admin/sources/{id}/collect` | Coleta manual imediata |
| GET | `/api/v1/admin/sources/{id}/runs` | Histórico de execuções |
| GET | `/api/v1/admin/jobs/purge` | Prévia da limpeza por retenção (dry-run) |
| POST | `/api/v1/admin/jobs/purge` | Executa a limpeza agora (vagas > 30 dias; score baixo é arquivado) |
| GET | `/api/v1/stats` | Contadores do painel (visíveis, novas 24 h, score ≥ 80, candidaturas, entrevistas...) |
| GET | `/actuator/health` | Health check |

> A aplicação **nunca envia candidaturas**: o Kanban apenas registra o que você fez. Quando uma candidatura
> tem próxima etapa agendada, um lembrete vai para o Telegram com menos de 24 h de antecedência.

### Encerramento e histórico das vagas

- **Greenhouse/Lever** devolvem o quadro completo da empresa: vaga ausente numa coleta bem-sucedida é
  marcada como **encerrada** (um feed vazio é ignorado, por segurança).
- **Buscas** (LinkedIn, Gupy, Workday, Vagas.com...) não trazem tudo: vaga não vista há
  `job-hunter.closure.stale-after-days` (21) dias é marcada como **encerrada**.
- Vaga encerrada que reaparece volta como `REPUBLISHED`.
- Quando a **própria fonte** altera título, descrição ou local, a versão anterior é guardada
  (`/versions`) e a vaga é reavaliada. Outra fonte com a mesma vaga não sobrescreve o conteúdo.

### Exemplo: adicionar uma nova busca na Gupy

A Gupy desativou a antiga API JSON (404); o coletor lê a página pública de busca
(`https://portal.gupy.io/job-search/term=...`, 12 vagas por página, `pages=N` na configuração da fonte,
padrão 2). Endpoints antigos já cadastrados são convertidos automaticamente.

```powershell
$gupy = (Invoke-RestMethod "http://localhost:8080/api/v1/companies?size=500").content | Where-Object slug -eq "gupy-busca"
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/admin/sources -ContentType "application/json" -Body (@{
  companyId = $gupy.id
  name = "Gupy: qa junior"
  sourceType = "GUPY"
  endpointUrl = "https://portal.gupy.io/job-search/term=qa%20junior"
} | ConvertTo-Json)
```

---

## ⚙️ Personalização

Tudo em `backend/src/main/resources/application.yml`:

```yaml
job-hunter:
  matching:
    minimum-notification-score: 65   # score mínimo para notificar
  notifications:
    worker-delay-ms: 900000          # ciclo de notificação (15 min)
  retention:
    enabled: true                    # limpeza automática de vagas
    max-age-days: 30                 # remove vagas publicadas há mais de 30 dias
    min-score: 60                    # abaixo disso a vaga é arquivada (ou removida, ver abaixo)
    archive-low-score: true          # true = arquiva score baixo; false = remove
    keep-favorites: true             # favoritas nunca são removidas
    worker-delay-ms: 86400000        # ciclo da limpeza (24 h)
  profile:
    desired-roles: [...]             # cargos desejados
    desired-technologies: [...]      # Java, Spring, AWS, Docker...
    desired-locations: [...]         # São Paulo, Remoto...
    negative-keywords: [...]         # Senior, Staff, Estágio...
```

### Regras do score (v2, multicritério)

Cada vaga recebe um score de 0 a 100 somando seis critérios (pesos em `job-hunter.matching.weights`):

| Critério | Peso |
|---|---:|
| Compatibilidade técnica (skills do perfil × tecnologias da vaga, com nível de domínio) | 30 |
| Alinhamento de carreira (trilha DevOps/SRE/Platform/AppSec/DevSecOps, sinais de CI/CD, IaC, cloud, segurança) | 25 |
| Senioridade (júnior, trainee, early career; pleno só se os requisitos forem compatíveis) | 15 |
| Remuneração e benefícios (faixa divulgada × pretensão do perfil) | 15 |
| Empresa e crescimento | 10 |
| Modelo de trabalho e localização | 5 |

Vagas predominantemente **operacionais** (suporte N1/N2, chamados, plantão) têm o alinhamento de carreira
reduzido pela metade. Depois entram as penalidades (sênior/staff, estágio, termos negativos, área não-tech,
vaga exclusiva para grupo não elegível). Informação ausente vira **incerteza explícita** (valor neutro),
nunca suposição. A explicação completa de cada vaga está em `GET /api/v1/jobs/{id}/evaluation`; o score
DevSecOps (0–100) mede só o alinhamento à trilha desejada.

> Score mínimo para notificar e para manter a vaga visível: **60** (configurável).

### 🧹 Retenção de vagas

A limpeza roda **no startup** (após o re-score) e depois a cada 24 h:

- vagas **publicadas há mais de 30 dias** (`job-hunter.retention.max-age-days`) são **removidas**. Quando a
  fonte não informa a data de publicação, vale a data em que a vaga foi vista pela primeira vez (`firstSeenAt`);
- vagas com **score abaixo de 60** (`job-hunter.retention.min-score`) são **arquivadas**
  (`archive-low-score: true`): somem do painel, das listagens e do contador, mas voltam sozinhas se uma
  mudança no perfil elevar o score. Com `archive-low-score: false` elas são removidas;
- na coleta, vagas **novas** abaixo do score mínimo ou com mais de 30 dias nem são gravadas (as buscas
  as trazem de novo no ciclo seguinte, já avaliadas com o perfil atualizado);
- **favoritas** (`keep-favorites: true`) e vagas **com candidatura** nunca são removidas nem arquivadas.
  Histórico de avaliações, versões e notificações das vagas removidas são limpos junto.

Para conferir e disparar manualmente:

```powershell
# Quantas vagas seriam removidas agora
Invoke-RestMethod http://localhost:8080/api/v1/admin/jobs/purge

# Executa a limpeza imediatamente
Invoke-RestMethod -Method Post http://localhost:8080/api/v1/admin/jobs/purge
```

### 🚨 Busca prioritária (URGÊNCIA)

Sempre que a aplicação inicia, **antes do fluxo normal**, as fontes prioritárias são coletadas
primeiro e os alertas são enviados na hora ao Telegram. Só depois o agendamento normal começa.

- **Empresas-alvo:** Santander/F1RST, Mercado Livre, Mastercard, Visa, Nubank, Itaú, BTG, Google,
  Microsoft e Amazon (`job-hunter.priority-search.companies`).
- **Cargos:** Trainee, Graduate Program, Early Career, New Grad, SDE I, Software Engineer I e
  Analyst/Engineer Junior. Estágio, aprendiz, sênior/pleno e níveis II/III ficam de fora.
- **Fontes:** uma busca LinkedIn (Brasil, 30 dias) por empresa + cargos de entrada, a Workday da
  Mastercard e as fontes já existentes do Nubank e do Santander, a busca de trainee do Itaú no LinkedIn,
  as buscas de trainee da Gupy (Itaú, BTG, Santander, Nubank) e as buscas de SDE / Software Engineer I.

Uma vaga só vira **🚨 URGÊNCIA** (alerta no Telegram e destaque no painel) quando, ao mesmo tempo:

1. é de uma **empresa-alvo**;
2. tem **cargo de entrada** (lista acima);
3. é de **tecnologia**: sinal no título (software, sistemas, dados, TI, desenvolvedor, engenharia de
   software...) ou, se o título for genérico, a descrição cita ao menos 2 tecnologias do perfil — ou,
   para programas como "Programa de Trainee 2026", menciona trilha de tecnologia/dados;
4. tem **score ≥ 60** (`job-hunter.priority-search.min-score`).

Assim, "ANL OPER ATACADO JR" no Itaú ou "Analista Junior de Inventário" no Mercado Livre **não** geram
urgência. A regra vale para qualquer fonte, a qualquer momento.

### 🚫 Vagas afirmativas não elegíveis

Vagas exclusivas para **PCD, mulheres** ou outros grupos (LGBTQIA+, pessoas trans, indígenas, 50+...)
recebem score 0: não são gravadas, não geram alerta e são removidas na limpeza do startup.
Vagas afirmativas para **pessoas negras (pretas e pardas)** continuam valendo. O título é avaliado
inteiro; na descrição só contam frases de exclusividade ("vaga exclusiva/afirmativa/destinada a...") —
frases genéricas de diversidade ("pessoas com deficiência são bem-vindas") não excluem a vaga.

---

## 🧪 Testes

```powershell
.\.tools\apache-maven-3.9.9\bin\mvn.cmd -f backend\pom.xml test
```

Cobrem: normalização de títulos/senioridade/modalidade, cálculo de score, penalidades (senior, staff, estágio) e limites 0–100.

---

## 🗺️ Roadmap

- [x] V0 — coleta estruturada + agregadores + Telegram + dedup + score
- [ ] Coletores adicionais: Workday, SmartRecruiters, Ashby, InfoJobs, oTrainee (HTML dinâmico via Playwright)
- [ ] PostgreSQL + Flyway (produção)
- [ ] Dashboard web (React + TypeScript)
- [ ] Kanban de candidaturas
- [ ] Múltiplos canais (Discord, Slack, e-mail) e múltiplos usuários

## 📁 Stack

Java 21 · Spring Boot 3.3 · Spring Data JPA · H2 (dev) · Jsoup · JUnit 5 · Maven

