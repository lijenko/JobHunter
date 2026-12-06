# HeadHunter AI — Análise de lacunas e plano de evolução do sistema existente

**Data:** 15/10/2026  
**Natureza:** proposta técnica, baseada na comparação entre `HeadHunter AI.md` (estado declarado da aplicação) e `Headhunter_AI_Especificacao_Produto.md` (visão do SaaS).  
**Importante:** esta análise **não** constitui revisão do repositório ou comprovação da implementação; estados de prontidão são os relatados no arquivo existente.

## 1. Decisão arquitetural

**Evoluir o monólito modular Java 21/Spring Boot 3.3.5 com React/Vite já existente.** Não reescrever em Next.js ou Node.js nem dividir em microsserviços para implementar o MVP. Adotar PostgreSQL como banco padrão de produção, com pgvector somente quando a busca vetorial for necessária. A ingestão de vagas deve ser global e compartilhada, e as decisões de exibição/ranking/notificação devem ser **por usuário**.

```
Fontes de vagas -> ingestão global -> jobs + job_enrichments + job_embeddings
                                         |
Usuário -> perfil versionado ------------+-> recuperação híbrida -> ranking personalizado
                                         |                          -> user_job_matches
                                         |                          -> radar diário
                                         |                          -> notificações individuais
                                         +-> feedback -> ajustes do perfil e do ranking
```

## 2. Comparação

| Área | Situação declarada no sistema atual | Evolução sugerida | Prioridade |
|---|---|---|---|
| Coletores, resiliência, normalização | Feitos: LinkedIn, Gupy, Greenhouse, Lever, Workday, outros | Preservar; medir cobertura, falhas e permissões das fontes | Manter |
| Deduplicação e versões | Três níveis; registro de alterações | Refinar mesma empresa + mesmo título para não fundir vagas distintas | P1 |
| Perfil e currículo | APIs prontas, UI ausente | Onboarding e confirmação de interpretação de perfil pela IA | P0 |
| Score | Seis critérios, pesos 30/25/15/15/10/5; trilha DevSecOps | Score por usuário; trilhas, requisitos e preferências flexíveis por perfil; medir qualidade antes de trocar pesos | P0 |
| Filtros | Regras por usuário, mas visibilidade calculada para o dono | Materializar estado por usuário, sem ocultação global | P0 crítico |
| Persistência de vagas | Novas vagas fora das regras do dono não são gravadas | Salvar vagas independentemente das preferências pessoais | P0 crítico |
| Favorito, descarte, alertado, urgência | Atributos em `jobs` | Estado, alertas e urgência por usuário | P0 crítico |
| Histórico de matching | `job_matches` existente | Associar usuário e versões do perfil/modelo; reprocessar só candidatos relevantes | P0 |
| IA | Cliente e tabela inicial; análise ainda não ligada | IA barata para estruturar vaga/perfil, cache compartilhado, embeddings seletivos, re-ranking opcional | P1 |
| Feedback | Descarte e filtros | Feedback com motivo e preferência persistente sob controle do usuário | P1 |
| Radar | Feed/alertas contínuos e URGÊNCIA em empresas-alvo do dono | Top 5–10 diárias novas por usuário, digest configurável, histórico e deduplicação de envio | P1 |
| Frontend | Painel HTML e tela React de configurações | Interface React para dashboard, perfil, vaga, explicação, feedback e radar; Kanban pode esperar | P0/P1 |
| Login | Um usuário em memória com HTTP Basic/form | Login real e controle de acesso a dados por `user_id` | P0 crítico |
| Banco | H2 padrão, PostgreSQL opcional, Flyway V1–V3 | PostgreSQL de produção, migrações incrementais, índices e constraints | P0 |
| Cobrança | Ausente | Assinatura e webhook idempotente após validação de uso | P2 |
| Operação | Agendamentos em um processo; uma thread para tarefas agendadas | Trabalho assíncrono controlado por filas/locks quando houver escala | P1/P2 |

## 3. Problemas de modelagem que bloqueiam o multiusuário

### 3.1 Desvincular coleta da avaliação do dono

No fluxo `CollectionService.ingest` descrito na documentação atual, uma nova vaga só é persistida se for recente **e visível** segundo as regras do usuário atual. Para um SaaS, isso causaria perda de vagas válidas para outros perfis.

**Alterar para:** coletar -> deduplicar -> normalizar -> persistir vaga global elegível por qualidade/recência/fonte -> enfileirar enriquecimento -> calcular recomendações para usuários elegíveis. Não executar filtros específicos do usuário como condição de persistência global.

### 3.2 Tirar estado individual de `jobs`

O arquivo atual identifica em `jobs`: `match_score`, `devsecops_score`, `favorite`, `notified`, `urgent`, `archived`, `discarded`, `hidden_reason`. Essas informações precisam ser separadas entre atributos globais da vaga e atributos relativos ao usuário.

**Modelo conceitual proposto:**

```text
jobs
  id, company_id, title, description, apply_url, source_id, status,
  identity_hash, content_hash, published_at, last_seen_at, ...

job_enrichments
  id, job_id, content_hash, schema_version, model_version,
  structured_requirements, career_family, seniority_evidence, processed_at

job_embeddings  [fase semântica]
  job_id, content_hash, embedding_model, embedding, updated_at

candidate_profiles
  id, user_id, version, career_goals, ...

user_job_matches
  user_id, job_id, profile_version, scoring_version,
  score, career_alignment, reasons_json, calculated_at

user_job_states
  user_id, job_id, favorite, discarded, seen_at,
  hidden_reason, last_feedback_at, applied_at, ...

recommendation_runs
  id, user_id, radar_date, profile_version, ranking_version, status, created_at

recommendations
  id, run_id, job_id, rank, score, explanation_json, sent_at

notifications
  id, user_id, job_id, channel, kind, status, attempts, dedupe_key, ...

user_feedback
  id, user_id, job_id, action, reason, free_text, created_at

subscriptions [fase de cobrança]
  user_id, provider, customer_id, plan, status, period_end, ...
```

**Índices/controles:** chaves únicas `(user_id, job_id)` quando aplicável; índices `user_id + score`, `user_id + date`; deduplicação de notificação por usuário/canal/tipo; FKs e integridade referencial no PostgreSQL; políticas explícitas de exclusão; migração e backfill do usuário atual. Evitar criar linha para todo par usuário × vaga: pré-filtrar e materializar só candidatos relevantes ou exibidos.

### 3.3 Isolamento de API

Nos endpoints que hoje operam por ID (`/api/v1/applications/{id}`, `/api/v1/profile/...`, `/api/v1/jobs/{id}/...`), a verificação de autenticação não basta: garantir a associação `user_id = authenticatedUser.id` para operações do usuário. Vagas globais podem ser lidas por todos os assinantes autorizados, mas **estado privado, currículo, perfil, feedback e candidaturas nunca**.

### 3.4 Distinguir preferências do usuário dos parâmetros globais

Regras `profile.negative-keywords`, alinhamentos fixos com DevSecOps, empresas prioritárias e classificação `urgent` precisam de critérios específicos por perfil. A trilha DevSecOps permanece válida para o usuário original, não como pressuposto do sistema. Não assumir identidade para filtros de vagas afirmativas; deixar escolhas opcionais e explícitas, minimizando armazenamento de informações sensíveis.

## 4. Matching: evoluir, não substituir

**Versão inicial:** preservar o mecanismo `MatchingService` e `JobPreferenceFilter` como baseline rastreável. Separar requisitos eliminatórios (não aceitar estágio, remoto exterior etc.), preferências graduais (empresa desejada, transição de carreira) e informação desconhecida (salário não anunciado), para evitar penalizar ausência de informação como incompatibilidade.

**Camada semântica:**
1. Parser e/ou modelo econômico extrai requisitos da vaga **uma vez por `content_hash`**; resultados são compartilhados entre usuários.
2. Currículo + experiência + objetivos viram um perfil estruturado confirmado pelo usuário; reprocessar sob alteração de versão.
3. Recuperação com filtros, palavras-chave/taxonomia e, após avaliação, pgvector. Não avaliar todas as vagas para todos os usuários.
4. Ranking combina compatibilidade existente, proximidade semântica, objetivos e evidências — pesos calibrados por testes.
5. Explicação reutiliza os critérios/evidências existentes; LLM só para ambiguidades ou top matches quando justificar custo.
6. Feedback explícito: irrelevante por senioridade, operacional, empresa, modalidade, carreira, vaga repetida etc. Não inferir automaticamente uma exclusão permanente de um único clique.

**Evitar:** a mesma chamada de LLM para cada par usuário-vaga, pontuação como 'chance de contratação', marcar habilidade como experiência comprovada por similaridade, ou transformar o score por decreto sem medição.

**Métricas para o piloto:** Precision@5, rejeições por motivo, cliques no link oficial, taxa de vaga encerrada, recomendação repetida, cobertura de usuários e custo real de IA por usuário/mês.

## 5. Frontend e rotina diária

Prioridade de navegação React: login/cadastro -> onboarding/currículo -> confirmação do perfil -> meu radar (5–10 melhores) -> detalhe e motivos -> feedback -> configurações -> histórico. O Kanban e estimativas salariais podem ser liberados depois. **Manter React/Vite**; não migrar para Next.js só porque a especificação conceitual usou essa opção.

O radar diário precisa distinguir `coletado hoje` de `publicado hoje`, garantir links vivos quando possível, evitar repetição de vagas já vistas e permitir digest configurável. Integração de Telegram pode permanecer como opção, com canal/identificador por usuário; e-mail transacional pode ser canal adicional.

## 6. Segurança, fontes e sustentabilidade

- Autenticação real, segregação de dados entre usuários e testes de IDOR são bloqueadores de beta público.
- CSRF merece revisão: depender só de `SameSite=Strict` não é uma estratégia completa de proteção; considerar tokens e políticas adequadas ao modelo de autenticação.
- Migrar produção do H2 para PostgreSQL, preservar Flyway e planejar migração de dados. Não alterar tabelas existentes diretamente sem migrações testadas.
- Segurança do currículo: tratamento de arquivos, acessos privados, exportação/exclusão, retenção e LGPD. Consentimentos específicos e minimização.
- Governança de ingestão: limites de requisição, estabilidade, termos/permissões e plano contra mudanças de layout do LinkedIn/Gupy. Não considerar HTML guest como garantia de acesso comercial.
- Cobrança: R$ 9,90 é hipótese a validar. Controlar taxa de pagamento, tributação, inadimplência, churn, custo de suporte, infra, coleta e IA.
- Custo de IA: registrar tokens/custo por etapa, limitar orçamento diário, cache por `content_hash` e versão de perfil, batch quando útil e graceful fallback para ranking determinístico.
- O modelo atual descreve tarefas agendadas em uma thread. Não é impedimento para piloto pessoal, mas monitorar duração das coletas e eventualmente introduzir executores/filas e bloqueio de concorrência antes da escala.

## 7. Plano incremental de implementação

### Etapa 0 — Garantir que não haja regressão
- Criar branch de evolução e baseline de testes; preservar usuário existente e dados.
- Mapear os campos que hoje dependem do dono e as leituras/escritas envolvidas.
- Criar conjunto de 50–100 vagas rotuladas manualmente pelo primeiro usuário (boas/ruins e motivos).

### Etapa 1 — Base SaaS e persistência global (P0)
- PostgreSQL em ambiente de desenvolvimento/teste e migrations novas (V4+).
- Persistir vagas independentemente do dono.
- Introduzir `user_job_states` + matches por usuário; migrar favoritos, descarte, notas e notificações do dono.
- Ajustar serviços, endpoints, queries e testes de isolamento por usuário.
- Autenticação, cadastro, recuperação de acesso e autorização por recurso.

**Aceite:** duas contas com preferências opostas veem rankings diferentes; favoritar/descartar em A não altera B; vaga que não serve a A ainda fica disponível a B; B não pode consultar candidatura/perfil de A.

### Etapa 2 — Perfil e matching semântico (P0/P1)
- Completar telas de currículo, skills, experiências, objetivos e preferências.
- Adicionar interpretação de perfil com confirmação humana e versionamento.
- Ativar enriquecimento da vaga, com JSON validado, cache e telemetria de custo.
- Comparar baseline atual vs híbrido; adicionar embeddings apenas se elevarem a relevância na prática.
- Incluir feedback por motivo e ranking individual.

**Aceite:** usuário consegue corrigir a leitura que a IA faz de sua experiência; a correção altera recomendações; chamadas são reutilizadas entre usuários; nenhuma skill inventada aparece como comprovada.

### Etapa 3 — Radar e piloto fechado (P1)
- React: radar, detalhe, motivos, ações e histórico.
- Digest diário individual, preferências de horário/canal e deduplicação por usuário.
- Convite de 20–30 testadores, telemetria de relevância e monitoramento operacional.

**Aceite:** cada testador recebe sugestões independentes e explica por que aprovou/rejeitou as top 5; os custos por usuário são observáveis.

### Etapa 4 — Beta pago e operação (P2)
- Implementar plano gratuito/pago e cobrança com webhooks idempotentes.
- Termos, privacidade, consentimento, exclusão/exportação, suporte e alertas de falha.
- Validar conversão com pagamentos reais, não apenas intenção declarada.

**Aceite:** cobrança não libera acesso incorretamente após webhook repetido; cancelamentos e falhas têm comportamento definido; a margem por assinante é mensurada.

## 8. O que NÃO fazer agora

- Não reescrever em outra stack, nem criar microsserviços sem necessidade medida.
- Não criar aplicativos nativos antes de validar uso da web responsiva.
- Não usar LLM em cada comparação usuário-vaga.
- Não priorizar estimativa salarial elaborada, agente de candidatura automática ou módulos de entrevista antes da qualidade do radar.
- Não generalizar para todas as profissões no piloto: a taxonomia inicial de tecnologia já tem bom ponto de partida.

## 9. Decisões recomendadas

1. **Conservar** Java/Spring Boot + React/Vite, coletores, Flyway, matching explicável, perfil API, tracking e Telegram.
2. **Refatorar primeiro** a fronteira entre `jobs` compartilhadas e `user_job_*` individuais; este é o maior débito para SaaS.
3. **Priorizar a qualidade do ranking** usando teste A/B offline ou comparação do top 5 contra baseline, antes de aumentar custo de IA.
4. **Deixar cobrança por último**: primeiro validar relevância e adesão dos testadores.

---

**Resultado esperado:** converter um monitor personalizável de um usuário em headhunter multiusuário, com enriquecimento de vaga reutilizável, recomendação orientada à trajetória de carreira e custo de IA previsível — sem descartar o trabalho já realizado.
