package com.jobhunter.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.infrastructure.scheduler.CollectionScheduler;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.job.infrastructure.JobRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testes ponta a ponta da API (segurança, validação, serviços e banco), sem rede: o agendador de
 * coletas é substituído por um mock e a reavaliação assíncrona roda de forma síncrona.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apitest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=owner@test",
        "spring.web.resources.static-locations=classpath:/static/"
})
@AutoConfigureMockMvc
@WithMockUser(username = "owner@test")
class ApiIntegrationTest {

    @TestConfiguration
    static class SyncAsync {
        @Bean(name = "taskExecutor")
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @MockBean
    CollectionScheduler collectionScheduler;

    @Autowired org.springframework.web.context.WebApplicationContext context;
    MockMvc mvc;

    /** MockMvc com Spring Security e token CSRF em toda requisição (como o app faz). */
    @org.junit.jupiter.api.BeforeEach
    void setUpMvc() {
        mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()))
                .build();
    }
    @Autowired ObjectMapper json;
    @Autowired JobRepository jobs;
    @Autowired CompanyRepository companies;
    @Autowired com.jobhunter.account.application.AccountService accounts;
    @Autowired com.jobhunter.personalization.application.PersonalizationService personalization;
    @Autowired com.jobhunter.personalization.infrastructure.UserJobMatchRepository userMatches;
    @Autowired com.jobhunter.matching.application.JobEvaluationService evaluation;

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private Job newJob(String title) {
        Company company = companies.findBySlug("nubank").orElseThrow();
        Job job = new Job(company.getId(), UUID.randomUUID(), UUID.randomUUID().toString(), title,
                "https://example.com/apply", UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setDescription("Desenvolvimento de APIs REST com Java, Spring Boot, Docker, AWS e pipelines CI/CD.");
        job.setLocation("São Paulo, SP");
        job.setSeniority(Seniority.JUNIOR);
        job.setWorkMode(WorkMode.HYBRID);
        job.setPublishedAt(Instant.now().minus(Duration.ofDays(1)));
        evaluation.analyze(job, company);
        Job saved = jobs.save(job);
        personalization.evaluateForUser(owner(), saved);
        return saved;
    }

    private UUID owner() {
        return accounts.owner().getId();
    }

    /** Fixa a nota do dono para a vaga (testes que dependem de uma nota exata). */
    private void forceScore(Job job, int score) {
        var match = userMatches.findByUserIdAndJobId(owner(), job.getId())
                .orElseGet(() -> new com.jobhunter.personalization.domain.UserJobMatch(owner(), job.getId()));
        match.update(score, 50, true, null, false, 1, 1, "2.0");
        userMatches.save(match);
    }

    // ── Perfil e currículo ──

    @Test
    void perfilPodeSerEditadoEIncrementaVersao() throws Exception {
        int version = body(mvc.perform(get("/api/v1/profile")).andExpect(status().isOk())).path("version").asInt();

        mvc.perform(put("/api/v1/profile").contentType(MediaType.APPLICATION_JSON).content("""
                        {"headline":"Backend Java rumo a DevSecOps","careerGoal":"DevSecOps Engineer",
                         "targetRoles":["DevOps Engineer","SRE","Software Engineer"],"minSalary":5000}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headline").value("Backend Java rumo a DevSecOps"))
                .andExpect(jsonPath("$.version").value(version + 1))
                .andExpect(jsonPath("$.targetRoles.length()").value(3));

        mvc.perform(post("/api/v1/profile/skills").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Terraform\",\"proficiency\":\"LEARNING\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Terraform"));

        mvc.perform(post("/api/v1/profile/skills").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void curriculoEImportadoSemAlterarPerfilEPodeSerExcluido() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "curriculo.txt", "text/plain",
                "Experiência com Kubernetes, Terraform e Java em ambiente financeiro.".getBytes());

        JsonNode imported = body(mvc.perform(multipart("/api/v1/profile/resumes").file(file))
                .andExpect(status().isCreated()));
        assertThat(imported.path("detectedSkills").findValuesAsText("name")).contains("Kubernetes");
        String id = imported.path("resumeId").asText();

        mvc.perform(get("/api/v1/profile/resumes/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("Kubernetes")));

        mvc.perform(delete("/api/v1/profile/resumes/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/profile/resumes/" + id)).andExpect(status().isNotFound());

        mvc.perform(multipart("/api/v1/profile/resumes")
                        .file(new MockMultipartFile("file", "foto.png", "image/png", new byte[]{1, 2, 3})))
                .andExpect(status().isBadRequest());
    }

    // ── Candidaturas ──

    @Test
    void fluxoDeCandidaturaNoKanban() throws Exception {
        Job job = newJob("Desenvolvedor Java Júnior");
        forceScore(job, 80);

        JsonNode created = body(mvc.perform(post("/api/v1/applications/from-job/" + job.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SAVED"))
                .andExpect(jsonPath("$.companyName").value("Nubank"))
                .andExpect(jsonPath("$.jobMatchScore").isNumber()));
        String id = created.path("id").asText();

        // Idempotente: a mesma vaga devolve a mesma candidatura
        mvc.perform(post("/api/v1/applications/from-job/" + job.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        mvc.perform(post("/api/v1/applications/" + id + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPLIED\",\"note\":\"Enviada pelo site da empresa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedAt").isNotEmpty());

        mvc.perform(put("/api/v1/applications/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"recruiterName":"Ana","nextStep":"Entrevista RH","nextStepAt":"2030-01-10T14:00:00Z",
                         "salaryExpectation":6000,"feedback":"Perfil aderente"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextStep").value("Entrevista RH"))
                .andExpect(jsonPath("$.salaryExpectation").value(6000));

        mvc.perform(post("/api/v1/applications/" + id + "/notes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Recrutadora pediu portfólio\"}"))
                .andExpect(status().isCreated());

        assertThat(body(mvc.perform(get("/api/v1/applications/" + id + "/events")).andExpect(status().isOk()))
                .findValuesAsText("type")).containsExactlyInAnyOrder("CREATED", "STATUS_CHANGED", "FEEDBACK", "NOTE");

        JsonNode board = body(mvc.perform(get("/api/v1/applications/board")).andExpect(status().isOk()));
        assertThat(board).hasSize(13);
        JsonNode applied = null;
        for (JsonNode column : board) {
            if (column.path("status").asText().equals("APPLIED")) applied = column;
        }
        assertThat(applied).isNotNull();
        assertThat(applied.path("applications").findValuesAsText("id")).contains(id);

        mvc.perform(post("/api/v1/applications/" + id + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"NAO_EXISTE\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/v1/applications/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/applications/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void candidaturaManualSemVaga() throws Exception {
        mvc.perform(post("/api/v1/applications").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Empresa X\",\"jobTitle\":\"SRE Jr\",\"status\":\"APPLIED\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobId").isEmpty())
                .andExpect(jsonPath("$.appliedAt").isNotEmpty());

        mvc.perform(post("/api/v1/applications").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"\",\"jobTitle\":\"SRE Jr\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── Vagas ──

    @Test
    void descartarOcultaDaListagemERestaurarDevolve() throws Exception {
        Job job = newJob("Engenheiro de Software Júnior");
        forceScore(job, 80);

        mvc.perform(post("/api/v1/jobs/" + job.getId() + "/discard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discarded").value(true));
        assertThat(body(mvc.perform(get("/api/v1/jobs/recent?size=500"))).path("content").findValuesAsText("id"))
                .doesNotContain(job.getId().toString());
        assertThat(body(mvc.perform(get("/api/v1/jobs/recent?visibility=DISCARDED&size=500")))
                .path("content").findValuesAsText("id")).contains(job.getId().toString());

        mvc.perform(delete("/api/v1/jobs/" + job.getId() + "/discard")).andExpect(status().isOk());
        assertThat(body(mvc.perform(get("/api/v1/jobs/recent?size=500"))).path("content").findValuesAsText("id"))
                .contains(job.getId().toString());
    }

    @Test
    void avaliacaoHistoricoEVersoesDaVaga() throws Exception {
        Job job = newJob("Desenvolvedor Backend Java Júnior");

        mvc.perform(get("/api/v1/jobs/" + job.getId() + "/evaluation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").isNumber())
                .andExpect(jsonPath("$.criteria").isArray())
                .andExpect(jsonPath("$.devsecopsScore").isNumber());
        mvc.perform(get("/api/v1/jobs/" + job.getId() + "/matches")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/jobs/" + job.getId() + "/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/jobs/" + UUID.randomUUID() + "/evaluation")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/jobs/recent?visibility=OUTRA")).andExpect(status().isBadRequest());
    }

    @Test
    void statsTrazContadoresDoPainel() throws Exception {
        mvc.perform(get("/api/v1/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs").isNumber())
                .andExpect(jsonPath("$.newLast24h").isNumber())
                .andExpect(jsonPath("$.archivedJobs").isNumber())
                .andExpect(jsonPath("$.applicationsSent").isNumber())
                .andExpect(jsonPath("$.interviewsInProgress").isNumber());
    }

    // ── Configurações ──

    private static final String DEFAULT_SETTINGS = """
            {"seniorities":["TRAINEE","JUNIOR"],"includeUnknownSeniority":true,
             "workModes":["REMOTE","HYBRID","ONSITE"],"includeUnknownWorkMode":true,
             "onsiteLocations":["São Paulo"],"includeMetroRegion":true,"remoteScope":"BRAZIL",
             "eligibleGroups":["BLACK_BROWN"],
             "tracks":["DEVSECOPS","APPSEC","SRE","PLATFORM","DEVOPS","CLOUD","INFRASTRUCTURE","BACKEND","QA","DATA",
                       "SOFTWARE","TECH_PROGRAM","OTHER_TECH","UNKNOWN"],
             "hideOperational":false,"minScore":60,"excludedKeywords":[],"excludedCompanies":[],
             "sensitiveDataConsent":true}
            """;

    @Test
    void configuracoesEscondemEDevolvemVagas() throws Exception {
        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(DEFAULT_SETTINGS))
                .andExpect(status().isOk());
        Job job = newJob("Desenvolvedor Java Júnior");

        // Prévia: só pleno → a vaga júnior ficaria oculta (nada é gravado)
        String soPleno = DEFAULT_SETTINGS.replace("\"seniorities\":[\"TRAINEE\",\"JUNIOR\"]", "\"seniorities\":[\"MID\"]")
                .replace("\"includeUnknownSeniority\":true", "\"includeUnknownSeniority\":false");
        JsonNode preview = body(mvc.perform(post("/api/v1/settings/preview").contentType(MediaType.APPLICATION_JSON)
                .content(soPleno)).andExpect(status().isOk()));
        assertThat(preview.path("hiddenByRule").path("SENIORITY").asInt()).isPositive();
        assertThat(userMatches.findByUserIdAndJobId(owner(), job.getId())).isPresent();

        int version = body(mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(soPleno))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences.seniorities[0]").value("MID"))).path("version").asInt();

        // Reprovada no pré-filtro do usuário: não é materializada e some da lista dele (a vaga global continua)
        assertThat(userMatches.findByUserIdAndJobId(owner(), job.getId())).isEmpty();
        assertThat(jobs.findById(job.getId())).isPresent();
        assertThat(body(mvc.perform(get("/api/v1/jobs/recent?size=500"))).path("content").findValuesAsText("id"))
                .doesNotContain(job.getId().toString());
        // Sem avaliação gravada (reprovada no pré-filtro), o motivo vem das regras do usuário na hora
        assertThat(body(mvc.perform(get("/api/v1/jobs/" + job.getId()))).path("hiddenReason").asText())
                .isEqualTo("Nível Júnior não selecionado");

        // Voltar às regras anteriores devolve a vaga (o motivo de nível some)
        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(DEFAULT_SETTINGS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(version + 1));
        var back = userMatches.findByUserIdAndJobId(owner(), job.getId());
        assertThat(back).isPresent();
        assertThat(back.get().getHiddenReason() == null || !back.get().getHiddenReason().contains("Nível")).isTrue();
    }

    @Test
    void configuracoesValidamEntradaEOferecemOpcoes() throws Exception {
        mvc.perform(get("/api/v1/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences.minScore").isNumber());
        mvc.perform(get("/api/v1/settings/options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affirmativeGroups.length()").value(9))
                .andExpect(jsonPath("$.defaults.eligibleGroups.length()").value(0));
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("owner@test"))
                .andExpect(jsonPath("$.role").value("OWNER"));

        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(DEFAULT_SETTINGS.replace("\"workModes\":[\"REMOTE\",\"HYBRID\",\"ONSITE\"]", "\"workModes\":[]")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(DEFAULT_SETTINGS.replace("\"minScore\":60", "\"minScore\":150")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(DEFAULT_SETTINGS.replace("BLACK_BROWN", "OUTRO_GRUPO")))
                .andExpect(status().isBadRequest());
        // Grupos de vagas afirmativas são dado sensível: sem consentimento explícito, 400
        mvc.perform(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(DEFAULT_SETTINGS.replace("\"sensitiveDataConsent\":true", "\"sensitiveDataConsent\":false")))
                .andExpect(status().isBadRequest());
    }

    // ── Feedback (conjunto rotulado) ──

    @Test
    void feedbackFormaConjuntoRotuladoEMedeQualidade() throws Exception {
        Job boa = newJob("Engenheiro DevOps Júnior");
        Job ruim = newJob("Analista de Suporte Júnior");
        forceScore(ruim, 30);
        forceScore(boa, 85);

        mvc.perform(put("/api/v1/jobs/" + boa.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"RELEVANT\",\"reason\":\"GOOD_MATCH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("RELEVANT"))
                .andExpect(jsonPath("$.scoreAtLabel").value(85));
        mvc.perform(put("/api/v1/jobs/" + ruim.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"IRRELEVANT\",\"reason\":\"OPERATIONAL\",\"freeText\":\"só chamados\"}"))
                .andExpect(status().isOk());
        // Rotular de novo substitui (um rótulo por vaga)
        mvc.perform(put("/api/v1/jobs/" + ruim.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"IRRELEVANT\",\"reason\":\"CAREER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("CAREER"));

        JsonNode labels = body(mvc.perform(get("/api/v1/feedback/labels?jobIds=" + boa.getId() + "," + ruim.getId()))
                .andExpect(status().isOk()));
        assertThat(labels.path(boa.getId().toString()).asText()).isEqualTo("RELEVANT");

        JsonNode quality = body(mvc.perform(get("/api/v1/feedback/quality")).andExpect(status().isOk()));
        assertThat(quality.path("relevant").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(quality.path("rejectionsByReason").path("CAREER").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(quality.path("pairwiseAccuracy").isNumber()).isTrue();

        mvc.perform(put("/api/v1/jobs/" + boa.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"TALVEZ\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/jobs/" + ruim.getId() + "/feedback")).andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/jobs/" + UUID.randomUUID() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"RELEVANT\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithAnonymousUser
    void apiExigeAutenticacao() throws Exception {
        mvc.perform(get("/api/v1/profile"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(401, 302));
    }
}
