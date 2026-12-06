# Job Hunter — Monitor Inteligente de Vagas em Tecnologia

> Especificação funcional, técnica e arquitetural para um agregador de vagas focado em fintechs, bancos, empresas de tecnologia e programas de entrada no mercado.

---

## 1. Visão Geral

### 1.1. Nome provisório

**Job Hunter**

Outras opções:

- Fintech Jobs Radar
- Tech Jobs Radar
- BankTech Hunter
- EntryTech Jobs
- Dev Job Watcher
- JobPulse

### 1.2. Propósito

O Job Hunter é uma aplicação responsável por monitorar automaticamente páginas de carreiras, APIs públicas, feeds JSON e plataformas de recrutamento utilizadas por bancos, fintechs e empresas de tecnologia.

A aplicação identifica novas vagas, aplica filtros personalizados, calcula a compatibilidade com o perfil do usuário e envia notificações em canais como Telegram, Discord, Slack, e-mail ou push.

O foco inicial será em vagas de tecnologia para:

- Trainee
- Estágio
- Nível júnior
- Entry level
- Software Engineer I
- Desenvolvedor júnior
- DevOps júnior
- SRE júnior
- Cloud Engineer júnior
- QA Automation / SDET júnior

### 1.3. Problema

Vagas de entrada em empresas concorridas costumam:

- receber muitas candidaturas em poucas horas;
- ser divulgadas em plataformas diferentes;
- utilizar nomes de cargos pouco padronizados;
- desaparecer rapidamente;
- exigir acompanhamento manual de dezenas de páginas;
- aparecer primeiro na página de carreira e apenas depois em agregadores;
- não possuir filtros específicos por nível, tecnologia e modelo de trabalho.

### 1.4. Solução proposta

Criar um sistema que execute buscas automáticas em intervalos definidos, normalize as vagas coletadas, remova duplicidades, calcule um score de compatibilidade e notifique o usuário imediatamente quando uma oportunidade relevante for encontrada.

### 1.5. Público-alvo inicial

Profissionais em início de carreira que procuram vagas em tecnologia, principalmente em:

- bancos;
- fintechs;
- empresas de meios de pagamento;
- big techs;
- consultorias de tecnologia;
- marketplaces;
- empresas digitais.

### 1.6. Persona principal

**Nome:** Gabriel

**Perfil:** estudante ou profissional em início de carreira na área de tecnologia.

**Objetivos:**

- encontrar vagas júnior, trainee ou entry level;
- priorizar fintechs, bancos e empresas de tecnologia;
- receber alertas antes que a vaga alcance grande volume de candidatos;
- filtrar oportunidades compatíveis com Java, Spring Boot, TypeScript, Node.js, AWS, Docker, DevOps, SRE, backend e qualidade de software;
- acompanhar vagas remotas, híbridas ou localizadas em São Paulo.

**Dificuldades:**

- acompanhar muitas páginas diariamente;
- identificar vagas realmente júnior;
- diferenciar vagas novas de republicações;
- evitar vagas irrelevantes;
- descobrir rapidamente quais requisitos combinam com seu perfil.

---

## 2. Objetivos

### 2.1. Objetivo principal

Automatizar a descoberta de vagas relevantes em tecnologia e reduzir o tempo entre a publicação da vaga e a candidatura.

### 2.2. Objetivos específicos

- Monitorar páginas de carreira em intervalos configuráveis.
- Integrar com APIs e plataformas de recrutamento.
- Fazer scraping somente quando não existir alternativa estruturada.
- Normalizar dados provenientes de fontes diferentes.
- Detectar vagas novas, alteradas, republicadas ou removidas.
- Filtrar por cargo, senioridade, localidade, empresa e tecnologia.
- Calcular score de compatibilidade com o perfil do usuário.
- Enviar notificações em múltiplos canais.
- Disponibilizar uma API REST.
- Disponibilizar um dashboard web.
- Registrar histórico de vagas e candidaturas.
- Permitir expansão futura para um produto SaaS multiusuário.

### 2.3. Fora do escopo do MVP

- Candidatura automática em vagas.
- Preenchimento automático de formulários.
- Bypass de CAPTCHA.
- Automação de login em plataformas protegidas.
- Envio automático de currículo sem autorização explícita.
- Scraping agressivo ou em desacordo com termos de uso.
- Armazenamento de credenciais de sites de recrutamento.
- Geração automática de informações falsas em candidaturas.

---

## 3. Empresas monitoradas

### 3.1. Prioridade alta

- Nubank
- Mercado Livre
- Mercado Pago
- Itaú Unibanco
- Banco Inter
- C6 Bank
- BTG Pactual
- PicPay
- Stone
- PagBank
- Will Bank
- Neon
- Banco PAN
- XP Inc.
- Sicredi
- Sicoob
- CI&T
- iFood
- QuintoAndar

### 3.2. Prioridade média

- Santander
- Bradesco
- Banco do Brasil
- Caixa
- Safra
- BV
- Original
- Dock
- Celcoin
- Creditas
- RecargaPay
- CloudWalk
- InfinitePay
- Conta Azul
- Pismo
- Matera
- Zup Innovation
- Stefanini
- Compass UOL
- Thoughtworks
- Avenue
- Toro Investimentos
- B3
- Serasa Experian
- Cielo
- Getnet
- Rede
- Linx
- TOTVS
- Localiza
- Magazine Luiza
- Globo
- OLX Brasil
- VTEX
- Hotmart
- Gympass / Wellhub

### 3.3. Categorias futuras

- Big Techs
- HealthTechs
- RetailTechs
- LogTechs
- EdTechs
- InsurTechs
- GovTechs
- Consultorias
- Startups brasileiras
- Empresas internacionais com contratação remota no Brasil

---

## 4. Fluxo principal

```text
Scheduler executa a cada intervalo configurado
                │
                ▼
Seleciona fontes ativas para consulta
                │
                ▼
Consulta API, JSON, RSS ou página de carreira
                │
                ▼
Converte resposta para um modelo interno padronizado
                │
                ▼
Valida e normaliza título, empresa, local e descrição
                │
                ▼
Aplica filtros globais e personalizados
                │
                ▼
Calcula hash e procura duplicidades
                │
        ┌───────┴────────┐
        │                │
        ▼                ▼
  Já cadastrada      Nova ou alterada
        │                │
        ▼                ▼
Atualiza lastSeen    Persiste no banco
        │                │
        │                ▼
        │          Calcula match score
        │                │
        │                ▼
        │          Cria evento de notificação
        │                │
        └────────────────┤
                         ▼
                  Worker de notificações
                         │
                         ▼
             Telegram / Discord / E-mail
```

### 4.1. Frequência sugerida

O intervalo deve ser configurável por fonte.

Sugestão:

- APIs estáveis: a cada 5 minutos;
- plataformas com limites conhecidos: entre 5 e 15 minutos;
- páginas HTML simples: entre 15 e 30 minutos;
- páginas com navegador headless: entre 30 e 60 minutos;
- fontes instáveis ou pesadas: sob demanda ou poucas vezes ao dia.

> Consultas a cada 5 minutos em todas as fontes podem gerar bloqueios, custo desnecessário e consumo excessivo de recursos. O sistema deve aplicar rate limit, cache, jitter e políticas individuais por fonte.

---

## 5. Requisitos Funcionais

### RF-001 — Cadastro de empresas

O sistema deve permitir cadastrar empresas monitoradas.

Campos mínimos:

- nome;
- slug;
- site;
- página de carreiras;
- plataforma de recrutamento;
- status;
- prioridade;
- intervalo de coleta;
- estratégia de coleta;
- país;
- observações.

### RF-002 — Cadastro de fontes

Uma empresa pode possuir uma ou mais fontes.

Exemplos:

- API Greenhouse;
- API Lever;
- endpoint JSON próprio;
- página Gupy;
- página Workday;
- feed RSS;
- sitemap;
- HTML estático;
- HTML renderizado por JavaScript.

### RF-003 — Coleta automática

O sistema deve executar coletores de forma automática conforme o agendamento de cada fonte.

### RF-004 — Coleta manual

O administrador deve conseguir disparar uma coleta manual para diagnóstico.

### RF-005 — Normalização

O sistema deve converter respostas diferentes para um modelo unificado de vaga.

### RF-006 — Deduplicação

O sistema deve impedir o envio repetido da mesma vaga.

### RF-007 — Identificação de alterações

O sistema deve identificar mudanças relevantes em vagas já conhecidas.

Exemplos:

- descrição alterada;
- localidade alterada;
- modalidade alterada;
- salário adicionado;
- vaga encerrada;
- vaga republicada.

### RF-008 — Filtros por cargo

O usuário deve conseguir selecionar cargos e áreas de interesse.

### RF-009 — Filtros por senioridade

O usuário deve conseguir selecionar níveis de interesse.

### RF-010 — Filtros por localização

O usuário deve conseguir selecionar cidades, estados, países e modalidades de trabalho.

### RF-011 — Filtros por tecnologia

O usuário deve conseguir informar tecnologias desejadas e tecnologias bloqueadas.

### RF-012 — Score de compatibilidade

O sistema deve calcular uma nota de compatibilidade entre a vaga e o perfil do usuário.

### RF-013 — Notificações

O sistema deve enviar notificações para os canais configurados pelo usuário.

### RF-014 — Histórico

O usuário deve conseguir consultar vagas encontradas anteriormente.

### RF-015 — Favoritos

O usuário deve conseguir favoritar vagas.

### RF-016 — Status de candidatura

O usuário deve conseguir marcar uma vaga como:

- não avaliada;
- interessada;
- currículo enviado;
- em processo seletivo;
- entrevista;
- desafio técnico;
- oferta;
- rejeitada;
- encerrada;
- ignorada.

### RF-017 — Pesquisa

O dashboard deve permitir pesquisa textual em título, empresa e descrição.

### RF-018 — Estatísticas

O sistema deve exibir estatísticas de vagas coletadas, vagas relevantes e candidaturas.

### RF-019 — Configuração de canais

O usuário deve conseguir ativar ou desativar Telegram, Discord, Slack, e-mail ou push.

### RF-020 — Silenciamento

O usuário deve conseguir silenciar empresas, cargos, palavras ou fontes.

### RF-021 — Importação de currículo

Em uma versão futura, o sistema poderá extrair tecnologias e experiências de um currículo para configurar o perfil.

### RF-022 — Auditoria

A aplicação deve registrar ações administrativas e eventos importantes.

---

## 6. Requisitos Não Funcionais

### RNF-001 — Disponibilidade

O MVP deve buscar disponibilidade mínima de 99% quando hospedado em ambiente de produção.

### RNF-002 — Desempenho

A API deve responder, em condições normais, em até 500 ms para consultas simples.

### RNF-003 — Escalabilidade

Coletores e notificadores devem poder ser executados de forma independente.

### RNF-004 — Resiliência

Falhas em uma fonte não devem interromper a coleta das demais.

### RNF-005 — Idempotência

Reprocessar uma mesma resposta não deve criar registros duplicados.

### RNF-006 — Segurança

- senhas armazenadas com algoritmo seguro;
- tokens criptografados ou protegidos por secrets manager;
- autenticação e autorização;
- rate limit na API;
- validação de entrada;
- logs sem dados sensíveis;
- princípio do menor privilégio.

### RNF-007 — Observabilidade

O sistema deve disponibilizar:

- logs estruturados;
- métricas;
- health checks;
- tracing opcional;
- alertas de falha.

### RNF-008 — Manutenibilidade

A inclusão de uma nova plataforma ou fonte não deve exigir alterações no núcleo da aplicação.

### RNF-009 — Testabilidade

Regras de filtro, deduplicação e score devem possuir testes unitários.

### RNF-010 — Conformidade

O sistema deve respeitar:

- termos de uso das plataformas;
- robots.txt quando aplicável;
- limites de requisição;
- LGPD;
- políticas de privacidade;
- propriedade intelectual dos conteúdos coletados.

---

## 7. Casos de Uso

### UC-001 — Encontrar nova vaga

**Ator:** Scheduler

**Fluxo principal:**

1. O scheduler identifica uma fonte pronta para execução.
2. O sistema seleciona o coletor adequado.
3. O coletor consulta a fonte.
4. O sistema transforma o conteúdo em vagas normalizadas.
5. O sistema calcula o identificador único.
6. O sistema verifica se a vaga já existe.
7. O sistema persiste a nova vaga.
8. O sistema calcula compatibilidade com perfis ativos.
9. O sistema cria notificações.
10. O worker envia as notificações.

### UC-002 — Ignorar vaga duplicada

1. Uma vaga é coletada.
2. O hash ou identificador externo já existe.
3. O sistema atualiza o campo `last_seen_at`.
4. Nenhuma nova notificação é criada.

### UC-003 — Notificar alteração relevante

1. Uma vaga já existente é coletada novamente.
2. O hash de conteúdo é diferente.
3. O sistema compara as versões.
4. O sistema registra o histórico.
5. Caso a alteração seja relevante, envia uma notificação de atualização.

### UC-004 — Configurar perfil

1. O usuário acessa as configurações.
2. Seleciona níveis, cargos, locais e tecnologias.
3. Define pesos de compatibilidade.
4. Salva o perfil.
5. O sistema passa a utilizar os novos critérios.

### UC-005 — Acompanhar candidatura

1. O usuário abre uma vaga.
2. Marca como “currículo enviado”.
3. Adiciona data, observação e link da candidatura.
4. O sistema registra a alteração no histórico.

---

## 8. Filtros personalizados

### 8.1. Senioridade

```text
[x] Trainee
[x] Junior
[x] Entry Level
[x] Software Engineer I
[x] Associate
[x] Intern / Estágio
[ ] Pleno
[ ] Senior
[ ] Staff
[ ] Principal
[ ] Manager
```

### 8.2. Cargos

```text
[x] Software Engineer
[x] Backend Developer
[x] Java Developer
[x] Full Stack Developer
[x] DevOps Engineer
[x] Site Reliability Engineer
[x] Cloud Engineer
[x] Platform Engineer
[x] QA Automation Engineer
[x] SDET
[ ] Data Engineer
[ ] Data Scientist
[ ] Product Manager
```

### 8.3. Localização

```text
[x] Remoto no Brasil
[x] São Paulo
[x] Grande São Paulo
[x] Híbrido
[ ] Presencial fora de São Paulo
[ ] Internacional
```

### 8.4. Tecnologias desejadas

```text
[x] Java
[x] Spring Boot
[x] TypeScript
[x] Node.js
[x] PostgreSQL
[x] AWS
[x] Docker
[x] Kubernetes
[x] GitHub Actions
[x] REST APIs
[x] Prometheus
[x] Grafana
[x] Selenium
[x] Appium
[x] Cucumber
```

### 8.5. Termos negativos

- Senior
- Staff
- Principal
- Lead
- Manager
- Director
- Architect
- 5+ years
- 7+ years
- especialista
- coordenação
- liderança técnica

### 8.6. Regras de exceção

Um termo negativo não deve eliminar automaticamente uma vaga quando aparecer apenas em textos como:

- “mentoria de desenvolvedores seniores”;
- “interação com staff engineers”;
- “plano de carreira até senior”.

A análise deve considerar o título, a seção de requisitos e o contexto da palavra.

---

## 9. Score de Compatibilidade

### 9.1. Exemplo

```text
Score: 95/100

Empresa: Nubank
Cargo: Software Engineer I

+20 Senioridade compatível
+15 Localização compatível
+15 Java
+10 Spring Boot
+10 AWS
+10 Docker
+10 PostgreSQL
+5 Salário divulgado
+5 Vaga publicada recentemente
```

### 9.2. Fórmula inicial

```text
score = seniorityScore
      + roleScore
      + locationScore
      + technologyScore
      + companyScore
      + freshnessScore
      + salaryScore
      - negativeKeywordPenalty
      - experiencePenalty
```

### 9.3. Pesos sugeridos

| Critério | Peso máximo |
|---|---:|
| Senioridade | 25 |
| Cargo | 20 |
| Tecnologias | 25 |
| Localização | 10 |
| Empresa prioritária | 5 |
| Publicação recente | 5 |
| Salário divulgado | 5 |
| Modelo de trabalho | 5 |
| Total | 100 |

### 9.4. Penalidades

| Condição | Penalidade |
|---|---:|
| Senior no título | -80 |
| Staff ou Principal | -100 |
| Exige mais de 5 anos | -40 |
| Local incompatível | -30 |
| Tecnologia principal incompatível | -20 |
| Vaga expirada | -100 |

### 9.5. Faixas

- **90–100:** match excelente;
- **75–89:** match alto;
- **60–74:** match moderado;
- **40–59:** match baixo;
- **0–39:** provavelmente irrelevante.

### 9.6. Evolução com IA

Uma versão futura poderá usar embeddings ou LLM para comparar:

- currículo;
- perfil do LinkedIn;
- experiências;
- descrição da vaga;
- requisitos obrigatórios;
- requisitos desejáveis.

A IA não deve substituir as regras determinísticas do MVP. Ela deve funcionar como uma camada complementar.

---

## 10. Arquitetura

### 10.1. Abordagem recomendada

Para o MVP, recomenda-se um **monólito modular** com separação clara entre domínios.

Isso reduz a complexidade operacional e mantém espaço para evolução futura.

Módulos principais:

- Identity
- Companies
- Sources
- Collection
- Jobs
- Matching
- Notifications
- Applications
- Administration
- Observability

### 10.2. Clean Architecture

```text
┌───────────────────────────────────────────────┐
│ Frameworks & Drivers                          │
│ Spring Boot, PostgreSQL, Telegram, Playwright │
├───────────────────────────────────────────────┤
│ Interface Adapters                            │
│ Controllers, Repositories, Collectors, DTOs   │
├───────────────────────────────────────────────┤
│ Application                                   │
│ Use Cases, Services, Commands, Queries        │
├───────────────────────────────────────────────┤
│ Domain                                        │
│ Entities, Value Objects, Rules, Events        │
└───────────────────────────────────────────────┘
```

### 10.3. Ports & Adapters

#### Portas de entrada

- REST API;
- scheduler;
- comandos administrativos;
- eventos de fila;
- tarefas manuais.

#### Portas de saída

- repositórios;
- clientes HTTP;
- browser headless;
- Telegram;
- Discord;
- Slack;
- e-mail;
- fila;
- armazenamento de arquivos;
- métricas.

### 10.4. Diagrama de componentes

```mermaid
flowchart LR
    Scheduler --> CollectionService
    AdminAPI --> CollectionService
    CollectionService --> CollectorFactory
    CollectorFactory --> GreenhouseCollector
    CollectorFactory --> LeverCollector
    CollectorFactory --> GupyCollector
    CollectorFactory --> WorkdayCollector
    CollectorFactory --> HtmlCollector
    CollectorFactory --> BrowserCollector

    GreenhouseCollector --> Normalizer
    LeverCollector --> Normalizer
    GupyCollector --> Normalizer
    WorkdayCollector --> Normalizer
    HtmlCollector --> Normalizer
    BrowserCollector --> Normalizer

    Normalizer --> DeduplicationService
    DeduplicationService --> JobRepository
    JobRepository --> PostgreSQL
    DeduplicationService --> MatchingService
    MatchingService --> NotificationQueue
    NotificationQueue --> NotificationWorker
    NotificationWorker --> Telegram
    NotificationWorker --> Discord
    NotificationWorker --> Email
```

### 10.5. DDD

DDD faz sentido apenas nos domínios com regras relevantes.

Bounded contexts sugeridos:

- **Job Discovery:** coleta, normalização e deduplicação;
- **Matching:** filtros e score;
- **Notification:** entrega e retry;
- **Application Tracking:** acompanhamento de candidaturas;
- **Identity:** usuários, planos e permissões.

Não é necessário aplicar DDD tático em classes simples de CRUD.

### 10.6. SOLID

- **S:** cada coletor conhece apenas uma estratégia de fonte.
- **O:** novas plataformas são adicionadas por implementação, sem alterar o núcleo.
- **L:** qualquer coletor pode substituir a interface `JobCollector`.
- **I:** separar coleta, normalização e autenticação em contratos menores.
- **D:** serviços dependem de interfaces, não de implementações concretas.

### 10.7. Padrões

#### Strategy Pattern

Usado para estratégias de coleta.

```java
public interface JobCollector {
    CollectionResult collect(JobSource source);
}
```

#### Factory Pattern

Seleciona o coletor correto.

```java
public interface CollectorFactory {
    JobCollector getCollector(SourceType sourceType);
}
```

#### Adapter Pattern

Converte respostas externas para o modelo interno.

#### Repository Pattern

Abstrai persistência de vagas, empresas e notificações.

#### Outbox Pattern

Garante consistência entre persistência da vaga e criação da notificação.

#### Circuit Breaker

Evita chamadas repetidas para fontes indisponíveis.

#### Retry com backoff

Reexecuta chamadas temporariamente falhas.

---

## 11. Estrutura de packages

```text
com.jobhunter
├── JobHunterApplication.java
├── shared
│   ├── config
│   ├── exception
│   ├── http
│   ├── observability
│   ├── persistence
│   ├── security
│   └── util
├── identity
│   ├── domain
│   ├── application
│   ├── infrastructure
│   └── presentation
├── company
│   ├── domain
│   ├── application
│   ├── infrastructure
│   └── presentation
├── source
│   ├── domain
│   ├── application
│   ├── infrastructure
│   └── presentation
├── collection
│   ├── domain
│   ├── application
│   ├── infrastructure
│   │   ├── collector
│   │   │   ├── greenhouse
│   │   │   ├── lever
│   │   │   ├── gupy
│   │   │   ├── workday
│   │   │   ├── ashby
│   │   │   ├── smartrecruiters
│   │   │   ├── html
│   │   │   └── browser
│   │   └── scheduler
│   └── presentation
├── job
│   ├── domain
│   ├── application
│   ├── infrastructure
│   └── presentation
├── matching
│   ├── domain
│   ├── application
│   ├── infrastructure
│   └── presentation
├── notification
│   ├── domain
│   ├── application
│   ├── infrastructure
│   │   ├── telegram
│   │   ├── discord
│   │   ├── slack
│   │   └── email
│   └── presentation
└── applicationtracking
    ├── domain
    ├── application
    ├── infrastructure
    └── presentation
```

---

## 12. Modelo de domínio

### 12.1. Entidades principais

- User
- UserProfile
- Company
- JobSource
- Job
- JobVersion
- JobTechnology
- FilterProfile
- MatchResult
- NotificationChannel
- Notification
- Application
- CollectionRun
- AuditEvent

### 12.2. Entidade Job

```java
public class Job {
    private UUID id;
    private UUID companyId;
    private UUID sourceId;
    private String externalId;
    private String title;
    private String normalizedTitle;
    private String description;
    private String applyUrl;
    private String sourceUrl;
    private String location;
    private WorkMode workMode;
    private Seniority seniority;
    private EmploymentType employmentType;
    private BigDecimal salaryMin;
    private BigDecimal salaryMax;
    private String salaryCurrency;
    private Instant publishedAt;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private Instant closedAt;
    private JobStatus status;
    private String identityHash;
    private String contentHash;
}
```

### 12.3. Value Objects

- JobTitle
- Location
- SalaryRange
- Technology
- JobIdentity
- MatchScore
- SourceEndpoint
- CollectionInterval

### 12.4. Eventos de domínio

- JobDiscovered
- JobUpdated
- JobClosed
- JobRepublished
- HighMatchJobFound
- NotificationRequested
- NotificationDelivered
- NotificationFailed
- ApplicationStatusChanged

---

## 13. Banco de Dados

### 13.1. Tecnologia

- PostgreSQL para produção;
- SQLite para protótipo local muito simples;
- Flyway para migrações;
- Redis opcional para cache, locks e filas leves.

### 13.2. Diagrama entidade-relacionamento

```mermaid
erDiagram
    USERS ||--|| USER_PROFILES : has
    USERS ||--o{ FILTER_PROFILES : owns
    USERS ||--o{ NOTIFICATION_CHANNELS : configures
    USERS ||--o{ APPLICATIONS : tracks
    COMPANIES ||--o{ JOB_SOURCES : has
    COMPANIES ||--o{ JOBS : publishes
    JOB_SOURCES ||--o{ JOBS : discovers
    JOBS ||--o{ JOB_VERSIONS : contains
    JOBS ||--o{ JOB_TECHNOLOGIES : uses
    FILTER_PROFILES ||--o{ MATCH_RESULTS : generates
    JOBS ||--o{ MATCH_RESULTS : receives
    MATCH_RESULTS ||--o{ NOTIFICATIONS : creates
    JOB_SOURCES ||--o{ COLLECTION_RUNS : executes
```

### 13.3. Tabela companies

```sql
CREATE TABLE companies (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    slug VARCHAR(150) NOT NULL UNIQUE,
    website_url TEXT,
    careers_url TEXT,
    category VARCHAR(50),
    priority SMALLINT NOT NULL DEFAULT 3,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

### 13.4. Tabela job_sources

```sql
CREATE TABLE job_sources (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    name VARCHAR(150) NOT NULL,
    source_type VARCHAR(50) NOT NULL,
    endpoint_url TEXT NOT NULL,
    configuration JSONB NOT NULL DEFAULT '{}'::jsonb,
    polling_interval_seconds INTEGER NOT NULL DEFAULT 900,
    next_run_at TIMESTAMPTZ,
    last_success_at TIMESTAMPTZ,
    last_failure_at TIMESTAMPTZ,
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

### 13.5. Tabela jobs

```sql
CREATE TABLE jobs (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    source_id UUID NOT NULL REFERENCES job_sources(id),
    external_id VARCHAR(255),
    title VARCHAR(300) NOT NULL,
    normalized_title VARCHAR(300),
    description TEXT,
    apply_url TEXT NOT NULL,
    source_url TEXT,
    location VARCHAR(300),
    work_mode VARCHAR(30),
    seniority VARCHAR(30),
    employment_type VARCHAR(30),
    salary_min NUMERIC(14,2),
    salary_max NUMERIC(14,2),
    salary_currency VARCHAR(10),
    published_at TIMESTAMPTZ,
    first_seen_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL,
    closed_at TIMESTAMPTZ,
    status VARCHAR(30) NOT NULL,
    identity_hash VARCHAR(64) NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    raw_payload JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

### 13.6. Índices

```sql
CREATE UNIQUE INDEX ux_jobs_source_external_id
    ON jobs(source_id, external_id)
    WHERE external_id IS NOT NULL;

CREATE INDEX ix_jobs_identity_hash ON jobs(identity_hash);
CREATE INDEX ix_jobs_status ON jobs(status);
CREATE INDEX ix_jobs_first_seen_at ON jobs(first_seen_at DESC);
CREATE INDEX ix_jobs_company_id ON jobs(company_id);
CREATE INDEX ix_jobs_seniority ON jobs(seniority);
CREATE INDEX ix_jobs_work_mode ON jobs(work_mode);
CREATE INDEX ix_jobs_title_search
    ON jobs USING GIN (to_tsvector('portuguese', title));
```

### 13.7. Histórico de versões

```sql
CREATE TABLE job_versions (
    id UUID PRIMARY KEY,
    job_id UUID NOT NULL REFERENCES jobs(id),
    version_number INTEGER NOT NULL,
    title VARCHAR(300) NOT NULL,
    description TEXT,
    location VARCHAR(300),
    content_hash VARCHAR(64) NOT NULL,
    payload JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(job_id, version_number)
);
```

### 13.8. Auditoria

```sql
CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    actor_id UUID,
    event_type VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100),
    entity_id UUID,
    metadata JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

### 13.9. Locks distribuídos

Para impedir que duas instâncias processem a mesma fonte:

- ShedLock com PostgreSQL;
- Redis lock;
- `SELECT ... FOR UPDATE SKIP LOCKED`;
- advisory locks do PostgreSQL.

---

## 14. Coleta de vagas

### 14.1. Ordem de preferência

1. API oficial documentada.
2. Endpoint JSON público utilizado pela página.
3. Feed RSS ou sitemap.
4. HTML estático.
5. Browser headless.

### 14.2. Interface do coletor

```java
public interface JobCollector {
    boolean supports(JobSource source);
    CollectionResult collect(JobSource source);
}
```

### 14.3. Resultado da coleta

```java
public record CollectionResult(
    UUID sourceId,
    Instant startedAt,
    Instant finishedAt,
    List<ExternalJob> jobs,
    int httpStatus,
    boolean success,
    String errorCode,
    String errorMessage
) {}
```

### 14.4. Modelo externo intermediário

```java
public record ExternalJob(
    String externalId,
    String title,
    String description,
    String location,
    String applyUrl,
    String sourceUrl,
    Instant publishedAt,
    Map<String, Object> metadata,
    String rawPayload
) {}
```

---

## 15. Plataformas de recrutamento

> Endpoints e formatos podem mudar. Cada integração deve possuir testes de contrato, monitoramento e fallback.

### 15.1. Greenhouse

Características:

- geralmente oferece dados estruturados;
- vagas possuem identificador externo;
- pode apresentar departamentos, escritórios e localização;
- baixo custo de processamento quando comparado a scraping.

Estratégia:

1. identificar o board token da empresa;
2. consultar o endpoint público aplicável;
3. converter vagas para `ExternalJob`;
4. armazenar o identificador externo;
5. usar o link oficial de candidatura.

### 15.2. Lever

Características:

- costuma expor listagens estruturadas;
- permite recuperar título, categorias, localidade e descrição;
- possui identificadores estáveis em muitas implementações.

### 15.3. Gupy

Estratégia:

- preferir endpoints JSON consumidos pelo frontend;
- mapear paginação;
- identificar tenant ou empresa;
- não depender exclusivamente do HTML renderizado;
- tratar mudanças de contrato.

### 15.4. Workday

Desafios:

- múltiplas versões e configurações;
- requisições POST com payload específico;
- paginação própria;
- campos variáveis por tenant;
- proteções adicionais em alguns sites.

Estratégia:

- implementar adaptador por família de configuração;
- manter exemplos de payload versionados;
- evitar browser headless quando o backend puder ser consultado diretamente.

### 15.5. Ashby

Estratégia:

- localizar o identificador da organização;
- consultar dados estruturados quando disponíveis;
- normalizar departamentos, localizações e modalidades.

### 15.6. SmartRecruiters

Estratégia:

- consultar endpoints públicos quando permitidos;
- tratar paginação;
- aplicar cache condicional;
- utilizar identificadores de vaga.

### 15.7. Sites próprios

Para sites próprios:

- verificar dados estruturados Schema.org `JobPosting`;
- verificar JSON-LD;
- verificar chamadas XHR/fetch;
- procurar sitemap de vagas;
- utilizar Jsoup quando o HTML contiver os dados;
- utilizar Playwright quando os dados dependerem de JavaScript.

---

## 16. Scraping

### 16.1. Jsoup

Utilizar quando:

- o HTML já contém as vagas;
- não há necessidade de executar JavaScript;
- a paginação é baseada em links ou parâmetros simples.

### 16.2. Playwright

Utilizar quando:

- o conteúdo só aparece após renderização;
- há chamadas JavaScript difíceis de reproduzir;
- é necessário interagir com filtros;
- Selenium não oferece vantagem específica.

### 16.3. Selenium

Pode ser utilizado, mas Playwright tende a oferecer uma API mais moderna para automação de browser e espera automática.

### 16.4. Regras de scraping responsável

- respeitar limites;
- utilizar user-agent identificável;
- aplicar timeout;
- evitar concorrência agressiva;
- armazenar ETag e Last-Modified quando disponíveis;
- usar cache;
- não contornar CAPTCHA;
- não tentar burlar autenticação;
- interromper coleta após bloqueios repetidos;
- revisar termos de uso.

### 16.5. Rate limit

Configuração por fonte:

```yaml
rate-limit:
  max-requests-per-minute: 6
  max-concurrency: 1
  timeout-seconds: 20
  retry-attempts: 3
  backoff-seconds: 5
```

### 16.6. Jitter

Adicionar variação aleatória ao agendamento evita padrões rígidos.

```text
intervalo configurado: 15 minutos
jitter: até 90 segundos
execução real: entre 15m00s e 16m30s
```

### 16.7. Retry

Erros passíveis de retry:

- timeout;
- HTTP 408;
- HTTP 429;
- HTTP 500;
- HTTP 502;
- HTTP 503;
- HTTP 504;
- falha temporária de DNS.

Erros normalmente não repetidos imediatamente:

- HTTP 400;
- HTTP 401;
- HTTP 403;
- HTTP 404;
- seletor HTML inválido;
- contrato incompatível.

### 16.8. Circuit breaker

Exemplo:

```text
5 falhas consecutivas
        │
        ▼
fonte entra em estado OPEN por 30 minutos
        │
        ▼
tentativa de health check
        │
   ┌────┴────┐
   ▼         ▼
sucesso     falha
   │         │
CLOSED     OPEN novamente
```

---

## 17. Normalização

### 17.1. Título

Exemplos de equivalência:

| Título original | Título normalizado |
|---|---|
| Software Engineer I | Software Engineer |
| Pessoa Desenvolvedora Backend Jr | Backend Developer |
| Engenheiro de Software Júnior | Software Engineer |
| Analista DevOps Jr | DevOps Engineer |
| Site Reliability Engineer I | SRE |

### 17.2. Senioridade

Regras por prioridade:

1. título;
2. categoria da plataforma;
3. seção de requisitos;
4. anos de experiência;
5. descrição completa.

### 17.3. Modalidade

Valores internos:

- REMOTE
- HYBRID
- ONSITE
- FLEXIBLE
- UNKNOWN

### 17.4. Tipo de contratação

- FULL_TIME
- PART_TIME
- INTERNSHIP
- TRAINEE
- CONTRACTOR
- TEMPORARY
- APPRENTICE
- UNKNOWN

### 17.5. Tecnologias

Criar dicionário de aliases:

```yaml
java:
  - java
  - java 17
  - java 21
spring:
  - spring
  - spring boot
  - spring framework
aws:
  - aws
  - amazon web services
kubernetes:
  - kubernetes
  - k8s
javascript:
  - javascript
  - js
typescript:
  - typescript
  - ts
```

---

## 18. Anti-duplicação

### 18.1. Estratégias

Ordem sugerida:

1. `source_id + external_id`;
2. URL canônica;
3. hash de identidade;
4. similaridade textual;
5. análise de republicação.

### 18.2. Identity hash

Campos:

```text
companySlug
normalizedTitle
normalizedLocation
employmentType
externalId, quando existir
```

Exemplo:

```text
SHA-256("nubank|software-engineer|sao-paulo|full-time")
```

### 18.3. Content hash

Campos:

```text
title
description
location
workMode
salary
requirements
```

### 18.4. Republicação

Uma vaga pode ser considerada republicada quando:

- estava encerrada e reaparece;
- recebe novo identificador externo;
- possui descrição muito semelhante;
- possui mesmo cargo, empresa e local;
- reaparece após um período mínimo configurado.

A republicação deve criar um evento, mas pode manter vínculo com a vaga original.

---

## 19. Backend

### 19.1. Stack sugerida

- Java 21;
- Spring Boot;
- Spring Web;
- Spring Data JPA;
- Spring Validation;
- Spring Security;
- Spring Scheduler;
- Spring Actuator;
- PostgreSQL;
- Flyway;
- Resilience4j;
- ShedLock;
- Jsoup;
- Playwright;
- Testcontainers;
- JUnit 5;
- Mockito;
- WireMock;
- MapStruct opcional.

### 19.2. Scheduler

```java
@Scheduled(fixedDelayString = "${jobs.scheduler.delay-ms}")
public void schedulePendingSources() {
    sourceExecutionService.executeDueSources();
}
```

Para produção, o scheduler não deve possuir uma expressão fixa para todas as fontes. Ele deve buscar fontes cujo `next_run_at <= now()`.

### 19.3. Processamento concorrente

```text
Scheduler
   │
   ▼
Busca fontes vencidas
   │
   ▼
Reserva lote com lock
   │
   ▼
Executor com concorrência limitada
   │
   ├── fonte 1
   ├── fonte 2
   └── fonte 3
```

### 19.4. DTO de vaga

```java
public record JobResponse(
    UUID id,
    String company,
    String title,
    String seniority,
    String location,
    String workMode,
    List<String> technologies,
    Integer matchScore,
    String applyUrl,
    Instant firstSeenAt,
    Instant publishedAt
) {}
```

### 19.5. Endpoints REST

#### Vagas

```text
GET    /api/v1/jobs
GET    /api/v1/jobs/{id}
GET    /api/v1/jobs/search
POST   /api/v1/jobs/{id}/favorite
DELETE /api/v1/jobs/{id}/favorite
```

#### Empresas

```text
GET    /api/v1/companies
POST   /api/v1/admin/companies
PUT    /api/v1/admin/companies/{id}
PATCH  /api/v1/admin/companies/{id}/status
```

#### Fontes

```text
GET    /api/v1/admin/sources
POST   /api/v1/admin/sources
PUT    /api/v1/admin/sources/{id}
POST   /api/v1/admin/sources/{id}/collect
GET    /api/v1/admin/sources/{id}/runs
```

#### Perfil e filtros

```text
GET    /api/v1/profile
PUT    /api/v1/profile
GET    /api/v1/filter-profiles
POST   /api/v1/filter-profiles
PUT    /api/v1/filter-profiles/{id}
DELETE /api/v1/filter-profiles/{id}
```

#### Candidaturas

```text
GET    /api/v1/applications
POST   /api/v1/applications
PATCH  /api/v1/applications/{id}/status
POST   /api/v1/applications/{id}/notes
```

### 19.6. Paginação

```text
GET /api/v1/jobs?page=0&size=20&sort=firstSeenAt,desc
```

### 19.7. Filtros de consulta

```text
GET /api/v1/jobs?
    company=nubank&
    seniority=JUNIOR&
    workMode=REMOTE&
    technology=JAVA&
    minimumScore=75&
    status=OPEN
```

### 19.8. Validação

- URLs válidas;
- intervalos mínimos de polling;
- score entre 0 e 100;
- nomes obrigatórios;
- enumerações válidas;
- payload máximo;
- conteúdo HTML sanitizado.

### 19.9. Exception handling

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(ResourceNotFoundException ex) {
        // implementação
    }
}
```

Utilizar Problem Details para respostas padronizadas.

---

## 20. Notificações

### 20.1. Canais

- Telegram;
- Discord;
- Slack;
- E-mail;
- Push web;
- WhatsApp em versão futura.

### 20.2. Recomendação para MVP

Telegram como canal principal por possuir:

- bot API simples;
- baixo custo;
- entrega rápida;
- suporte a links e formatação;
- integração simples com backend.

### 20.3. Template Telegram

```text
🚀 Nova vaga encontrada!

🏢 Empresa: Nubank
💼 Cargo: Software Engineer I
📊 Match: 95/100
🎯 Nível: Júnior
📍 Local: São Paulo / Remoto
🕒 Encontrada: agora

🛠 Tecnologias:
Java, Spring Boot, PostgreSQL, AWS

✅ Principais matches:
• Senioridade compatível
• Java e Spring Boot
• Modelo remoto
• Empresa prioritária

🔗 Candidatar-se: https://...
```

### 20.4. Template de atualização

```text
♻️ Vaga atualizada

Empresa: Nubank
Cargo: Software Engineer I

Alterações detectadas:
• Modalidade alterada para híbrido
• AWS adicionada aos requisitos
• Faixa salarial adicionada

Link: https://...
```

### 20.5. Fila de notificações

Estados:

- PENDING
- PROCESSING
- DELIVERED
- RETRYING
- FAILED
- CANCELLED

### 20.6. Retry

```text
Tentativa 1: imediata
Tentativa 2: após 30 segundos
Tentativa 3: após 2 minutos
Tentativa 4: após 10 minutos
Tentativa 5: após 1 hora
```

### 20.7. Dead-letter queue

Notificações que excederem o limite de tentativas devem ser encaminhadas para revisão.

### 20.8. Agrupamento

Para evitar spam:

```text
12 vagas encontradas em 5 minutos

Nubank: 2
Itaú: 4
Mercado Livre: 3
Stone: 3
```

O usuário poderá escolher:

- notificação imediata;
- resumo a cada 15 minutos;
- resumo diário;
- apenas vagas com score mínimo.

---

## 21. Frontend

### 21.1. Stack

- React;
- TypeScript;
- Vite;
- Tailwind CSS;
- React Query;
- React Router;
- Zod;
- Recharts;
- biblioteca de componentes opcional.

### 21.2. Telas

#### Login

- e-mail e senha;
- login social futuro;
- recuperação de senha.

#### Dashboard

Cards:

- vagas novas hoje;
- vagas com score acima de 80;
- empresas monitoradas;
- fontes com falha;
- candidaturas ativas;
- entrevistas agendadas.

#### Lista de vagas

- filtros laterais;
- ordenação;
- score;
- favoritos;
- status;
- paginação ou scroll infinito.

#### Detalhe da vaga

- descrição;
- requisitos;
- tecnologias;
- score detalhado;
- histórico de alterações;
- link oficial;
- ações de candidatura.

#### Empresas

- status da fonte;
- última coleta;
- número de vagas;
- prioridade;
- plataforma utilizada.

#### Configuração de filtros

- senioridade;
- cargos;
- tecnologias;
- localidades;
- termos negativos;
- score mínimo.

#### Candidaturas

Formato kanban:

```text
Interessado → Candidatado → Entrevista → Desafio → Oferta
```

#### Administração

- fontes;
- execuções;
- logs;
- erros;
- reprocessamento;
- feature flags.

### 21.3. Componentes

- JobCard
- MatchScoreBadge
- TechnologyTag
- CompanyLogo
- WorkModeBadge
- SeniorityBadge
- FilterDrawer
- ApplicationKanban
- SourceHealthCard
- CollectionRunTable

---

## 22. SaaS

### 22.1. Multi-tenant

Cada registro do usuário deve possuir vínculo com tenant quando aplicável.

Opções:

- banco compartilhado com coluna `tenant_id`;
- schema por tenant;
- banco por tenant.

Para o início, usar banco compartilhado com isolamento lógico.

### 22.2. Plano Free

- até 20 empresas;
- coleta com intervalo maior;
- 1 perfil de filtro;
- Telegram ou e-mail;
- histórico de 30 dias;
- score básico.

### 22.3. Plano Premium

- mais de 100 empresas;
- coleta prioritária;
- múltiplos perfis;
- múltiplos canais;
- histórico completo;
- match avançado;
- resumo com IA;
- importação de currículo;
- alertas personalizados;
- exportação.

### 22.4. Assinatura

Possibilidades:

- Stripe;
- Mercado Pago;
- Pagar.me;
- Asaas.

### 22.5. Métricas SaaS

- usuários ativos;
- conversão free para premium;
- churn;
- vagas notificadas;
- notificações abertas;
- cliques em candidaturas;
- tempo até candidatura;
- custo por usuário;
- taxa de entrega.

---

## 23. Segurança

### 23.1. Autenticação

- JWT de curta duração;
- refresh token rotacionado;
- sessão revogável;
- MFA futuro.

### 23.2. Autorização

Perfis:

- USER
- PREMIUM_USER
- ADMIN
- OPERATOR

### 23.3. Secrets

Nunca armazenar em Git:

- tokens de bots;
- senhas de banco;
- chaves JWT;
- chaves de API;
- credenciais SMTP.

### 23.4. Proteções

- CORS restritivo;
- CSP no frontend;
- rate limit;
- sanitização de HTML;
- prevenção de SSRF;
- allowlist de protocolos;
- timeouts HTTP;
- tamanho máximo de resposta;
- bloqueio de IPs privados em URLs configuráveis.

### 23.5. SSRF

Como administradores podem cadastrar URLs de coleta, o backend deve impedir acesso a:

- localhost;
- metadados de cloud;
- redes privadas;
- serviços internos;
- protocolos diferentes de HTTP e HTTPS.

---

## 24. Deploy

### 24.1. Docker

Serviços do MVP:

```text
backend
frontend
postgres
redis opcional
prometheus opcional
grafana opcional
```

### 24.2. Docker Compose

```yaml
services:
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: jobhunter
      POSTGRES_USER: jobhunter
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
    volumes:
      - postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U jobhunter -d jobhunter"]
      interval: 10s
      timeout: 5s
      retries: 5

  backend:
    build: ./backend
    depends_on:
      postgres:
        condition: service_healthy
    environment:
      SPRING_PROFILES_ACTIVE: production
      DATABASE_URL: jdbc:postgresql://postgres:5432/jobhunter
      DATABASE_USERNAME: jobhunter
      DATABASE_PASSWORD: ${POSTGRES_PASSWORD}
      TELEGRAM_BOT_TOKEN: ${TELEGRAM_BOT_TOKEN}
    ports:
      - "8080:8080"

  frontend:
    build: ./frontend
    ports:
      - "3000:80"

volumes:
  postgres_data:
```

### 24.3. Railway

Adequado para:

- protótipo;
- MVP;
- PostgreSQL gerenciado;
- deploy rápido.

### 24.4. Render

Adequado para:

- web service;
- workers;
- cron jobs;
- banco gerenciado.

### 24.5. VPS

Adequado para:

- maior controle;
- menor custo em uso constante;
- execução de browser headless;
- Docker Compose;
- observabilidade própria.

Exige responsabilidade por:

- segurança;
- atualizações;
- backups;
- firewall;
- disponibilidade.

### 24.6. AWS

Arquitetura possível:

```text
Route 53
   │
CloudFront
   │
S3 frontend

API Gateway ou ALB
   │
ECS Fargate / EC2
   │
RDS PostgreSQL
   │
SQS para notificações
   │
CloudWatch
```

Para o MVP individual, AWS pode adicionar complexidade desnecessária.

---

## 25. CI/CD

### 25.1. Pipeline backend

```text
Checkout
   ↓
Configura Java 21
   ↓
Cache Maven/Gradle
   ↓
Lint e análise estática
   ↓
Testes unitários
   ↓
Testes de integração
   ↓
Build
   ↓
Build da imagem Docker
   ↓
Scan de vulnerabilidades
   ↓
Push da imagem
   ↓
Deploy
   ↓
Smoke test
```

### 25.2. Pipeline frontend

```text
Checkout
   ↓
Configura Node.js
   ↓
Instala dependências
   ↓
Lint
   ↓
Typecheck
   ↓
Testes
   ↓
Build
   ↓
Deploy
```

### 25.3. Branches

- `main`: produção;
- `develop`: integração opcional;
- `feature/*`;
- `fix/*`;
- `chore/*`.

Para projeto individual, trunk-based development também é uma boa opção.

### 25.4. Quality gates

- testes aprovados;
- cobertura mínima;
- zero vulnerabilidade crítica conhecida;
- migration validada;
- build reproduzível;
- smoke test aprovado.

---

## 26. Observabilidade

### 26.1. Logs

Formato JSON:

```json
{
  "timestamp": "2026-07-28T20:00:00Z",
  "level": "INFO",
  "service": "job-hunter-backend",
  "event": "collection_finished",
  "sourceId": "...",
  "company": "nubank",
  "jobsFound": 32,
  "newJobs": 2,
  "durationMs": 841
}
```

### 26.2. Métricas

- `collection_runs_total`;
- `collection_failures_total`;
- `collection_duration_seconds`;
- `jobs_discovered_total`;
- `jobs_updated_total`;
- `notifications_sent_total`;
- `notifications_failed_total`;
- `source_consecutive_failures`;
- `queue_pending_messages`;
- `http_client_requests_total`.

### 26.3. Health checks

- liveness;
- readiness;
- PostgreSQL;
- Redis;
- fila;
- disponibilidade de coletores críticos.

### 26.4. Alertas

- fonte sem sucesso há mais de 24 horas;
- aumento de HTTP 403 ou 429;
- fila acumulada;
- falha de notificações;
- banco indisponível;
- uso elevado de CPU ou memória;
- ausência anormal de vagas em fonte historicamente ativa.

---

## 27. Testes

### 27.1. Unitários

- normalização de título;
- detecção de senioridade;
- cálculo de score;
- geração de hash;
- filtros;
- regras de retry;
- templates de notificação.

### 27.2. Integração

- PostgreSQL com Testcontainers;
- Flyway;
- repositórios;
- outbox;
- endpoints REST;
- locks.

### 27.3. Contrato

Cada plataforma deve possuir fixtures ou respostas gravadas.

Exemplos:

```text
src/test/resources/contracts/greenhouse/jobs.json
src/test/resources/contracts/lever/postings.json
src/test/resources/contracts/gupy/jobs.json
```

### 27.4. E2E

- cadastrar fonte;
- executar coleta;
- detectar vaga;
- calcular score;
- persistir;
- enviar notificação simulada;
- exibir no frontend.

### 27.5. Testes de resiliência

- timeout;
- HTTP 429;
- resposta inválida;
- JSON incompleto;
- HTML alterado;
- fonte fora do ar;
- Telegram indisponível;
- banco reiniciado durante processamento.

---

## 28. Roadmap

### Versão 0 — Prova de conceito

Objetivo: provar a coleta e notificação.

- 3 empresas;
- 1 ou 2 plataformas;
- Telegram;
- SQLite ou PostgreSQL;
- scheduler;
- filtro por palavras-chave;
- hash simples;
- sem frontend.

### Versão 1 — MVP pessoal

- 20 empresas;
- Greenhouse;
- Lever;
- Gupy;
- Workday básico;
- sites HTML;
- PostgreSQL;
- score;
- Telegram;
- API REST;
- dashboard simples;
- favoritos;
- candidaturas.

### Versão 2 — Produto robusto

- mais de 100 empresas;
- múltiplos usuários;
- múltiplos canais;
- filas;
- Redis;
- observabilidade;
- histórico de versões;
- detecção de republicação;
- filtros avançados;
- importação de currículo.

### Versão 3 — SaaS

- planos;
- cobrança;
- multi-tenant;
- onboarding;
- limites por plano;
- relatórios;
- IA para matching;
- notificações inteligentes;
- analytics.

---

## 29. Plano de sprints

### Sprint 0 — Fundação

- criar repositório;
- configurar Java 21 e Spring Boot;
- configurar PostgreSQL;
- configurar Flyway;
- definir arquitetura;
- configurar Docker;
- configurar CI.

### Sprint 1 — Empresas e fontes

- CRUD de empresas;
- CRUD de fontes;
- modelo de coleta;
- scheduler;
- logs de execução;
- coleta manual.

### Sprint 2 — Primeiros coletores

- Greenhouse;
- Lever;
- normalização;
- persistência;
- deduplicação;
- testes de contrato.

### Sprint 3 — Matching

- filtros;
- senioridade;
- tecnologias;
- score;
- termos negativos;
- perfil pessoal.

### Sprint 4 — Telegram

- bot;
- template;
- fila de notificações;
- retry;
- idempotência;
- agrupamento.

### Sprint 5 — Dashboard

- React;
- lista de vagas;
- filtros;
- detalhe;
- favoritos;
- autenticação simples.

### Sprint 6 — Gupy e scraping

- Gupy;
- Jsoup;
- Playwright;
- rate limit;
- circuit breaker;
- monitoramento de fontes.

### Sprint 7 — Candidaturas

- status;
- observações;
- kanban;
- métricas pessoais;
- exportação.

### Sprint 8 — Produção

- deploy;
- backups;
- Prometheus;
- Grafana;
- alertas;
- hardening;
- documentação.

---

## 30. Backlog inicial

### Épico: Coleta

- [ ] Criar interface `JobCollector`.
- [ ] Criar `CollectorFactory`.
- [ ] Implementar Greenhouse.
- [ ] Implementar Lever.
- [ ] Implementar Gupy.
- [ ] Implementar Workday.
- [ ] Implementar SmartRecruiters.
- [ ] Implementar Ashby.
- [ ] Implementar Jsoup.
- [ ] Implementar Playwright.
- [ ] Criar retry com backoff.
- [ ] Criar circuit breaker.
- [ ] Criar rate limit por fonte.
- [ ] Criar logs de execução.

### Épico: Vagas

- [ ] Criar entidade Job.
- [ ] Criar migrations.
- [ ] Criar normalização.
- [ ] Criar identity hash.
- [ ] Criar content hash.
- [ ] Criar histórico de versões.
- [ ] Criar encerramento automático.
- [ ] Criar republicação.

### Épico: Matching

- [ ] Criar perfil de filtros.
- [ ] Criar dicionário de cargos.
- [ ] Criar dicionário de tecnologias.
- [ ] Detectar senioridade.
- [ ] Detectar modelo de trabalho.
- [ ] Calcular score.
- [ ] Explicar score.

### Épico: Notificações

- [ ] Integrar Telegram.
- [ ] Criar templates.
- [ ] Criar outbox.
- [ ] Criar worker.
- [ ] Criar retry.
- [ ] Criar dead-letter.
- [ ] Criar agrupamento.

### Épico: Frontend

- [ ] Criar autenticação.
- [ ] Criar dashboard.
- [ ] Criar lista de vagas.
- [ ] Criar filtros.
- [ ] Criar detalhes.
- [ ] Criar favoritos.
- [ ] Criar kanban de candidaturas.

### Épico: Infraestrutura

- [ ] Dockerfiles.
- [ ] Docker Compose.
- [ ] GitHub Actions.
- [ ] Deploy.
- [ ] Backups.
- [ ] Actuator.
- [ ] Prometheus.
- [ ] Grafana.
- [ ] Alertas.

---

## 31. Estrutura de repositório

```text
job-hunter/
├── backend/
│   ├── src/
│   ├── pom.xml
│   ├── Dockerfile
│   └── README.md
├── frontend/
│   ├── src/
│   ├── package.json
│   ├── Dockerfile
│   └── README.md
├── infrastructure/
│   ├── docker-compose.yml
│   ├── nginx/
│   ├── prometheus/
│   ├── grafana/
│   └── scripts/
├── docs/
│   ├── architecture/
│   ├── adr/
│   ├── diagrams/
│   ├── api/
│   └── collectors/
├── .github/
│   └── workflows/
├── .env.example
├── .gitignore
├── LICENSE
└── README.md
```

---

## 32. ADRs

### ADR-001 — Monólito modular no MVP

**Decisão:** utilizar monólito modular.

**Motivo:** menor custo operacional, deploy simples e domínio ainda em evolução.

**Consequência:** módulos devem manter baixo acoplamento para extração futura.

### ADR-002 — PostgreSQL como banco principal

**Decisão:** utilizar PostgreSQL.

**Motivo:** suporte a JSONB, índices, full-text search, locks e confiabilidade.

### ADR-003 — Telegram como primeiro canal

**Decisão:** implementar Telegram antes dos demais canais.

**Motivo:** integração simples e entrega rápida.

### ADR-004 — API antes de scraping

**Decisão:** priorizar fontes estruturadas.

**Motivo:** maior estabilidade e menor custo.

### ADR-005 — Playwright para páginas dinâmicas

**Decisão:** usar Playwright apenas quando não houver endpoint estruturado.

**Motivo:** browser headless consome mais recursos e possui maior fragilidade.

---

## 33. Configuração de exemplo

```yaml
spring:
  datasource:
    url: ${DATABASE_URL}
    username: ${DATABASE_USERNAME}
    password: ${DATABASE_PASSWORD}
  jpa:
    open-in-view: false
  flyway:
    enabled: true

job-hunter:
  scheduler:
    dispatcher-delay-ms: 30000
    batch-size: 10
    max-concurrency: 4
  collection:
    default-timeout-seconds: 20
    default-retry-attempts: 3
    default-polling-interval-seconds: 900
  matching:
    minimum-notification-score: 65
  notifications:
    telegram:
      enabled: true
      bot-token: ${TELEGRAM_BOT_TOKEN}
      chat-id: ${TELEGRAM_CHAT_ID}
```

---

## 34. Exemplo de seed de empresas

```yaml
companies:
  - name: Nubank
    slug: nubank
    category: FINTECH
    priority: 1
    careersUrl: "https://..."

  - name: Itaú Unibanco
    slug: itau
    category: BANK
    priority: 1
    careersUrl: "https://..."

  - name: Mercado Livre
    slug: mercado-livre
    category: MARKETPLACE
    priority: 1
    careersUrl: "https://..."
```

Os endpoints reais devem ficar em configuração administrativa e ser validados periodicamente.

---

## 35. Glossário

**ATS:** Applicant Tracking System, plataforma de recrutamento e gestão de candidaturas.

**Crawler:** componente que navega por fontes e encontra conteúdo.

**Scraper:** componente que extrai dados de páginas.

**Collector:** abstração responsável por consultar uma fonte e retornar vagas.

**Normalizer:** componente que converte dados externos para o modelo interno.

**Identity hash:** hash utilizado para identificar uma vaga.

**Content hash:** hash utilizado para detectar alterações no conteúdo.

**Outbox:** padrão para garantir publicação confiável de eventos após transação no banco.

**Jitter:** variação aleatória adicionada ao intervalo de execução.

**Circuit breaker:** mecanismo que interrompe chamadas para um serviço instável.

**Dead-letter queue:** local de mensagens que não puderam ser processadas.

**Match score:** nota de compatibilidade entre perfil e vaga.

---

## 36. Checklist do MVP

### Produto

- [ ] Objetivo validado.
- [ ] Lista inicial de empresas definida.
- [ ] Filtros pessoais configurados.
- [ ] Template de notificação aprovado.

### Backend

- [ ] Java 21.
- [ ] Spring Boot.
- [ ] PostgreSQL.
- [ ] Flyway.
- [ ] Scheduler.
- [ ] Coletores.
- [ ] Normalização.
- [ ] Deduplicação.
- [ ] Score.
- [ ] Telegram.

### Qualidade

- [ ] Testes unitários.
- [ ] Testes de integração.
- [ ] Testes de contrato.
- [ ] Logs estruturados.
- [ ] Tratamento de erros.
- [ ] Retry.
- [ ] Rate limit.

### Segurança

- [ ] Secrets fora do repositório.
- [ ] Validação de URLs.
- [ ] Proteção contra SSRF.
- [ ] Sanitização de HTML.
- [ ] Dependências atualizadas.

### Infraestrutura

- [ ] Docker.
- [ ] CI/CD.
- [ ] Deploy.
- [ ] Backup.
- [ ] Health checks.
- [ ] Monitoramento.

---

## 37. Próximo passo recomendado

Começar com uma prova de conceito sem frontend:

```text
3 empresas
2 plataformas de recrutamento
Spring Boot
PostgreSQL
Telegram
Filtro por palavras-chave
Deduplicação por externalId e hash
Deploy em Railway, Render ou VPS
```

Primeira entrega funcional:

1. cadastrar Nubank, Itaú e Mercado Livre;
2. implementar um coletor estruturado;
3. persistir vagas;
4. filtrar vagas júnior e trainee;
5. calcular score simples;
6. enviar alerta para Telegram;
7. registrar execução e falhas.

Após validar a confiabilidade da coleta, adicionar dashboard, candidaturas e novas plataformas.

---

## 38. Definição de pronto

Uma funcionalidade é considerada pronta quando:

- possui critérios de aceitação atendidos;
- possui testes relevantes;
- não expõe secrets;
- possui logs adequados;
- possui tratamento de erro;
- foi documentada;
- passou pelo pipeline;
- está disponível no ambiente definido;
- pode ser observada e diagnosticada.

---

## 39. Visão futura

O Job Hunter pode evoluir de um monitor pessoal para uma plataforma completa de inteligência de carreira.

Possíveis recursos:

- análise de currículo;
- recomendação de vagas;
- comparação de requisitos;
- geração de checklist de preparação;
- acompanhamento de processos seletivos;
- alertas sobre programas de trainee;
- histórico de vagas por empresa;
- análise de tecnologias mais pedidas;
- detecção de tendências do mercado;
- preparação para entrevistas baseada na vaga;
- geração assistida de carta de apresentação;
- integração com calendário;
- lembretes de entrevistas e desafios;
- extensão de navegador;
- aplicativo mobile.

O diferencial central deve permanecer o mesmo: **encontrar rapidamente vagas realmente compatíveis e permitir que o usuário se candidate antes da maioria dos concorrentes.**
