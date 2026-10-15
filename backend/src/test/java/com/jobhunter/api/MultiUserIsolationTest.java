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
import com.jobhunter.matching.application.JobEvaluationService;
import com.jobhunter.personalization.application.PersonalizationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Critérios de aceite da Etapa 1 do plano SaaS: duas contas com preferências opostas veem rankings diferentes;
 * favoritar/descartar em A não altera B; vaga que não serve a A continua disponível a B; B não acessa
 * candidatura, perfil nem rótulos de A.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=dono@test",
        "spring.web.resources.static-locations=classpath:/static/"
})
@AutoConfigureMockMvc
class MultiUserIsolationTest {

    @TestConfiguration
    static class SyncAsync {
        @Bean(name = "taskExecutor")
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @MockBean CollectionScheduler collectionScheduler;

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
    @Autowired JobEvaluationService evaluation;
    @Autowired PersonalizationService personalization;

    private static final RequestPostProcessor ANA = user("ana@test");
    private static final RequestPostProcessor BRUNO = user("bruno@test");

    private static String settings(String seniority) {
        return """
                {"seniorities":["%s"],"includeUnknownSeniority":false,
                 "workModes":["REMOTE","HYBRID","ONSITE"],"includeUnknownWorkMode":true,
                 "onsiteLocations":[],"includeMetroRegion":true,"remoteScope":"BRAZIL","eligibleGroups":[],
                 "tracks":["DEVSECOPS","APPSEC","SRE","PLATFORM","DEVOPS","CLOUD","INFRASTRUCTURE","BACKEND","QA","DATA",
                           "SOFTWARE","TECH_PROGRAM","OTHER_TECH","UNKNOWN"],
                 "hideOperational":false,"minScore":0,"excludedKeywords":[],"excludedCompanies":[],
                 "sensitiveDataConsent":false}
                """.formatted(seniority);
    }

    private JsonNode call(MockHttpServletRequestBuilder request, RequestPostProcessor who, int expectedStatus) throws Exception {
        ResultActions result = mvc.perform(request.with(who)).andExpect(status().is(expectedStatus));
        String body = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return body.isBlank() ? null : json.readTree(body);
    }

    private Job job(String title, Seniority seniority) {
        Company company = companies.findBySlug("nubank").orElseThrow();
        Job job = new Job(company.getId(), UUID.randomUUID(), UUID.randomUUID().toString(), title,
                "https://example.com/" + UUID.randomUUID(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setDescription("APIs REST com Java, Spring Boot, Docker e AWS.");
        job.setLocation("São Paulo, SP");
        job.setSeniority(seniority);
        job.setWorkMode(WorkMode.REMOTE);
        job.setPublishedAt(Instant.now().minus(Duration.ofDays(1)));
        evaluation.analyze(job, company);
        Job saved = jobs.save(job);
        personalization.evaluateForAllUsers(saved, company);
        return saved;
    }

    private java.util.List<String> visibleIds(RequestPostProcessor who) throws Exception {
        return call(get("/api/v1/jobs/recent?size=500"), who, 200).path("content").findValuesAsText("id");
    }

    @Test
    void contasComPreferenciasOpostasEEstadoSeparado() throws Exception {
        // Ana só quer júnior; Bruno só quer pleno (os dois passam a existir no primeiro acesso)
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings("JUNIOR")), ANA, 200);
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings("MID")), BRUNO, 200);

        Job junior = job("Desenvolvedor Java Júnior", Seniority.JUNIOR);
        Job pleno = job("Desenvolvedor Java Pleno", Seniority.MID);

        // Rankings diferentes; a vaga que não serve a um continua disponível ao outro
        assertThat(visibleIds(ANA)).contains(junior.getId().toString()).doesNotContain(pleno.getId().toString());
        assertThat(visibleIds(BRUNO)).contains(pleno.getId().toString()).doesNotContain(junior.getId().toString());

        // Favoritar em A não altera B
        call(post("/api/v1/jobs/" + junior.getId() + "/favorite"), ANA, 200);
        assertThat(call(get("/api/v1/jobs/" + junior.getId()), ANA, 200).path("favorite").asBoolean()).isTrue();
        assertThat(call(get("/api/v1/jobs/" + junior.getId()), BRUNO, 200).path("favorite").asBoolean()).isFalse();

        // Favorita fica visível para quem favoritou mesmo fora das regras dele
        call(post("/api/v1/jobs/" + pleno.getId() + "/favorite"), ANA, 200);
        assertThat(visibleIds(ANA)).contains(pleno.getId().toString());

        // Descartar em B não esconde para A
        call(post("/api/v1/jobs/" + pleno.getId() + "/discard"), BRUNO, 200);
        assertThat(visibleIds(BRUNO)).doesNotContain(pleno.getId().toString());
        assertThat(visibleIds(ANA)).contains(pleno.getId().toString());

        // Contadores são de cada um
        assertThat(call(get("/api/v1/stats"), BRUNO, 200).path("discardedJobs").asInt()).isEqualTo(1);
        assertThat(call(get("/api/v1/stats"), ANA, 200).path("discardedJobs").asInt()).isZero();
    }

    @Test
    void dadosPrivadosNaoVazamEntreContas() throws Exception {
        Job vaga = job("Engenheiro DevOps Júnior", Seniority.JUNIOR);

        // Candidatura de A: B não lê, não altera, não apaga e não vê na lista
        String appId = call(post("/api/v1/applications/from-job/" + vaga.getId()), ANA, 201).path("id").asText();
        call(get("/api/v1/applications/" + appId), BRUNO, 404);
        call(put("/api/v1/applications/" + appId).contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"x\"}"), BRUNO, 404);
        call(post("/api/v1/applications/" + appId + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"REJECTED\"}"), BRUNO, 404);
        call(get("/api/v1/applications/" + appId + "/events"), BRUNO, 404);
        call(delete("/api/v1/applications/" + appId), BRUNO, 404);
        assertThat(call(get("/api/v1/applications"), BRUNO, 200).findValuesAsText("id")).doesNotContain(appId);
        call(get("/api/v1/applications/" + appId), ANA, 200);
        // A mesma vaga pode ter a candidatura de B, separada
        String bApp = call(post("/api/v1/applications/from-job/" + vaga.getId()), BRUNO, 201).path("id").asText();
        assertThat(bApp).isNotEqualTo(appId);

        // Perfil: cada um tem o seu
        call(put("/api/v1/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"headline\":\"Perfil da Ana\",\"targetRoles\":[\"SRE\"]}"), ANA, 200);
        assertThat(call(get("/api/v1/profile"), BRUNO, 200).path("headline").asText()).isNotEqualTo("Perfil da Ana");
        String anaSkill = call(post("/api/v1/profile/skills").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Terraform\"}"), ANA, 201).path("id").asText();
        call(delete("/api/v1/profile/skills/" + anaSkill), BRUNO, 404);

        // Rótulos (feedback) e configurações: cada um vê só os seus
        call(put("/api/v1/jobs/" + vaga.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"label\":\"RELEVANT\"}"), ANA, 200);
        assertThat(call(get("/api/v1/feedback/quality"), BRUNO, 200).path("labeled").asInt()).isZero();
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings("JUNIOR")), ANA, 200);
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings("TRAINEE")), BRUNO, 200);
        mvc.perform(get("/api/v1/settings").with(ANA))
                .andExpect(jsonPath("$.preferences.seniorities.length()").value(1))
                .andExpect(jsonPath("$.preferences.seniorities[0]").value("JUNIOR"));

        // Quem é quem
        assertThat(call(get("/api/v1/me"), BRUNO, 200).path("email").asText()).isEqualTo("bruno@test");
    }
}
