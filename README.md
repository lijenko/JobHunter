# Job Hunter

[![CI](https://github.com/lijenko/JobHunter/actions/workflows/ci.yml/badge.svg)](https://github.com/lijenko/JobHunter/actions/workflows/ci.yml)

Coleta vagas de tecnologia em várias fontes, compara cada uma com o perfil do usuário e avisa pelo Telegram quando
aparece algo relevante. Também acompanha as candidaturas em um Kanban.

É um projeto pessoal que uso na minha própria busca de emprego. Serve também para praticar segurança no
desenvolvimento: pipeline com verificações que bloqueiam o merge e infraestrutura AWS descrita em Terraform.

## O que faz

- **Coleta:** consulta LinkedIn, Gupy, Greenhouse, Lever, Ashby, Workday, Vagas.com, InfoJobs e páginas de carreira a
  cada 15 minutos por fonte. Junta a mesma vaga vinda de fontes diferentes e guarda as versões anteriores do anúncio.
- **Nota de 0 a 100:** seis critérios com pesos configuráveis (técnica 30, carreira 25, senioridade 15, remuneração 15,
  empresa 10, local 5). Cada nota vem com a explicação, e as avaliações do usuário ajustam o resultado.
- **Avisos:** alerta no Telegram e resumo diário por Telegram ou e-mail.
- **IA opcional:** leitura da vaga e do currículo por LLM (API compatível com OpenAI), com cache e limite diário de
  tokens. Vem desligada.
- **Estimativa salarial:** calculada a partir de vagas parecidas que divulgaram o salário.
- **Várias contas:** dados isolados por usuário, login com senha ou Google, exportação e exclusão da conta (LGPD).

## Como funciona

```mermaid
flowchart LR
    AG[Agendador] --> COL[Coletores<br/>um por tipo de fonte]
    COL --> ING[Normalização<br/>e deduplicação]
    ING --> NOTA[Nota por usuário]
    NOTA --> DB[(PostgreSQL)]
    NOTA --> FILA[Fila de notificações<br/>no banco]
    FILA --> TG[Telegram / e-mail]
    DB --> API[API REST] --> UI[React]
```

O backend é um monólito dividido por assunto (`collection`, `matching`, `notification`, `account`...), em geral com
pacotes `domain`, `application`, `infrastructure` e `presentation`. Decisões principais:

- **Fontes:** cada portal implementa a interface `JobCollector`. Uma fonte nova não altera o restante do fluxo.
- **Falhas externas:** pausa por domínio ao receber HTTP 429 e circuit breaker por fonte. Uma fonte fora do ar não para
  as outras.
- **Notificações:** gravadas no banco e enviadas depois por um worker, com novas tentativas. Uma falha do Telegram não
  desfaz a coleta.

## Stack

| Camada | Tecnologias |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, OAuth2 Client), Flyway, Jsoup, PDFBox |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS |
| Banco | PostgreSQL 17 (H2 em arquivo para desenvolvimento) |
| Testes | JUnit 5, MockMvc, Vitest, Testing Library |
| Entrega | Docker multi-stage, GitHub Actions, Terraform (AWS ECS Fargate, RDS, ALB, WAF) |

## Executando

Requisitos: Java 21, Maven 3.9 e Node.js 22.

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
| Atualizações | Dependabot agrupado por ecossistema | Não bloqueia | A03 Cadeia de suprimentos de software |
| Contêiner | Trivy na imagem final | CVE alta ou crítica corrigível no SO ou nas bibliotecas (exceções justificadas em [`.trivyignore`](.trivyignore)) | A03 Cadeia de suprimentos, A02 Configuração incorreta |
| DAST | OWASP ZAP baseline na aplicação rodando | Falta de CSP, X-Frame-Options ou X-Content-Type-Options ([`.zap/rules.tsv`](.zap/rules.tsv)) | A02 Configuração incorreta, A05 Injeção (XSS) |
| IaC | `terraform validate`, Checkov, Trivy config | Recurso sem criptografia, público ou sem logs | A02 Configuração incorreta, A09 Falhas de log e alerta |

Controles na própria aplicação: CSRF com cookie e header, sessão com cookie `HttpOnly` e `SameSite=Lax`, BCrypt,
limite de tentativas no login e no HTTP Basic, Content-Security-Policy no app React, `Referrer-Policy` e `Permissions-Policy`,
console do H2 desligado por padrão.

O Dependency-Check está configurado, mas só roda com uma chave da NVD no secret `NVD_API_KEY`, que ainda não foi
cadastrada. Sem ela o workflow registra um aviso e não analisa nada.

## Infraestrutura (AWS)

[`infra/terraform`](infra/terraform) descreve um ambiente de produção na AWS. O CI valida o código, mas não faz
`apply`: hoje a aplicação roda na minha máquina.

```mermaid
flowchart LR
    U[Usuário] -->|HTTPS| WAF[AWS WAF] --> ALB[ALB<br/>subnets públicas]
    ALB --> ECS[ECS Fargate<br/>subnets privadas]
    ECS --> RDS[(RDS PostgreSQL<br/>criptografado)]
    ECS -->|NAT| NET[Portais de vagas,<br/>Telegram, LLM]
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

## Limitações

- **Uma instância só:** o agendador não tem trava distribuída e o limite de tentativas fica em memória. Com duas
  réplicas, a coleta rodaria em dobro.
- **Transação longa:** a coleta de uma fonte, incluindo as chamadas HTTP, roda em uma única transação e segura uma
  conexão do banco nesse tempo. O próximo passo é buscar as vagas antes de abrir a transação.
- **Fontes sem API pública:** são lidas do HTML e podem parar de funcionar quando o site muda.
- **Nota por regras:** pesos e expressões foram definidos à mão e ajustados com o uso. A nota mede aderência ao perfil,
  não a chance de contratação.
- **Testes em H2:** a suíte usa H2 em modo PostgreSQL. Diferenças entre os dois bancos não aparecem no CI.
