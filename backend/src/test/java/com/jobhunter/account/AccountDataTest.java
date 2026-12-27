package com.jobhunter.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.domain.AiAnalysis;
import com.jobhunter.ai.infrastructure.AiAnalysisRepository;
import com.jobhunter.collection.infrastructure.scheduler.CollectionScheduler;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.JobEvaluationService;
import com.jobhunter.personalization.application.PersonalizationService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:accountdata;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=dono@lgpd.test",
        "spring.web.resources.static-locations=classpath:/static/"
})
class AccountDataTest {
    @TestConfiguration
    static class SyncAsync {
        @Bean(name = "taskExecutor")
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @MockBean CollectionScheduler collectionScheduler;

    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired JobRepository jobs;
    @Autowired CompanyRepository companies;
    @Autowired JobEvaluationService evaluation;
    @Autowired PersonalizationService personalization;
    @Autowired AiAnalysisRepository analyses;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .defaultRequest(get("/").with(csrf())).build();
    }

    private JsonNode call(MockHttpServletRequestBuilder request, RequestPostProcessor who, int expected) throws Exception {
        MvcResult result = mvc.perform(request.with(who)).andExpect(status().is(expected)).andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return body.isBlank() ? null : json.readTree(body);
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(request -> {
                    request.setRemoteAddr("10.9.0." + Math.abs(email.hashCode() % 200));
                    return request;
                }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"senha-forte-123\",\"acceptTerms\":true}".formatted(email)))
                .andExpect(status().isCreated());
    }

    private Job job() {
        Company company = companies.findBySlug("nubank").orElseThrow();
        Job job = new Job(company.getId(), UUID.randomUUID(), UUID.randomUUID().toString(), "Desenvolvedor Java Júnior",
                "https://example.com/" + UUID.randomUUID(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setDescription("APIs REST com Java, Spring Boot, Docker e AWS.");
        job.setSeniority(Seniority.JUNIOR);
        job.setWorkMode(WorkMode.REMOTE);
        job.setPublishedAt(Instant.now());
        evaluation.analyze(job, company);
        Job saved = jobs.save(job);
        personalization.evaluateForAllUsers(saved, company);
        return saved;
    }

    private long count(String sql, UUID userId) {
        return jdbc.queryForObject(sql, Long.class, userId);
    }

    @Test
    void cadastroExigeAceiteDosTermosEContasAntigasAceitamDepois() throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(request -> {
                    request.setRemoteAddr("10.9.1.1");
                    return request;
                }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ivo@lgpd.test\",\"password\":\"senha-forte-123\"}"))
                .andExpect(status().isBadRequest());

        register("ivo@lgpd.test");
        JsonNode me = call(get("/api/v1/me"), user("ivo@lgpd.test"), 200);
        assertThat(me.path("termsAccepted").asBoolean()).isTrue();
        assertThat(me.path("termsAcceptedAt").isNull()).isFalse();

        RequestPostProcessor jade = user("jade@lgpd.test");
        JsonNode before = call(get("/api/v1/me"), jade, 200);
        assertThat(before.path("termsAccepted").asBoolean()).isFalse();
        call(post("/api/v1/me/terms").contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"1999-01\"}"), jade, 400);
        JsonNode after = call(post("/api/v1/me/terms").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"" + before.path("termsVersion").asText() + "\"}"), jade, 200);
        assertThat(after.path("termsAccepted").asBoolean()).isTrue();

        assertThat(call(get("/api/v1/me"), user("dono@lgpd.test"), 200).path("termsAccepted").asBoolean()).isTrue();
        assertThat(call(get("/api/v1/auth/providers"), user("x@lgpd.test"), 200).path("termsVersion").asText())
                .isEqualTo(before.path("termsVersion").asText());
    }

    @Test
    void exportaEExcluiTudoDaContaSemAfetarOutras() throws Exception {
        register("gabi@lgpd.test");
        register("hugo@lgpd.test");
        RequestPostProcessor gabi = user("gabi@lgpd.test");
        RequestPostProcessor hugo = user("hugo@lgpd.test");
        UUID gabiId = UUID.fromString(call(get("/api/v1/me"), gabi, 200).path("id").asText());
        UUID hugoId = UUID.fromString(call(get("/api/v1/me"), hugo, 200).path("id").asText());

        Job vaga = job();
        for (RequestPostProcessor who : new RequestPostProcessor[] {gabi, hugo}) {
            call(post("/api/v1/profile/skills").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Kubernetes\",\"proficiency\":\"FAMILIAR\"}"), who, 201);
            call(post("/api/v1/applications/from-job/" + vaga.getId()), who, 201);
            call(post("/api/v1/jobs/" + vaga.getId() + "/favorite"), who, 200);
            call(put("/api/v1/jobs/" + vaga.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"label\":\"RELEVANT\"}"), who, 200);
        }

        for (UUID id : new UUID[] {gabiId, hugoId}) {
            analyses.save(new AiAnalysis(AiAnalysis.RESUME_EXTRACTION, "1", "modelo-teste", "hash-" + id, null, id)
                    .succeeded("{\"headline\":\"Dev Java\"}", null, 10, 5));
        }

        mvc.perform(get("/api/v1/me/export").with(gabi))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", Matchers.containsString("attachment")));
        JsonNode export = call(get("/api/v1/me/export"), gabi, 200);
        assertThat(export.path("account").path("email").asText()).isEqualTo("gabi@lgpd.test");
        assertThat(export.path("account").path("has_password").asBoolean()).isTrue();
        assertThat(export.toString()).doesNotContain("password_hash").doesNotContain("$2a$");
        assertThat(export.path("skills").findValuesAsText("name")).contains("Kubernetes");
        assertThat(export.path("applications")).hasSize(1);
        assertThat(export.path("applicationEvents").size()).isGreaterThan(0);
        assertThat(export.path("feedback")).hasSize(1);
        assertThat(export.path("jobStates").get(0).path("favorite").asBoolean()).isTrue();
        assertThat(export.path("settings")).hasSize(1);
        assertThat(export.path("aiAnalyses")).hasSize(1);
        assertThat(export.path("aiAnalyses").get(0).path("output").asText()).contains("Dev Java");

        call(delete("/api/v1/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmEmail\":\"outro@lgpd.test\",\"password\":\"senha-forte-123\"}"), gabi, 400);
        call(delete("/api/v1/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmEmail\":\"gabi@lgpd.test\",\"password\":\"errada-123456\"}"), gabi, 400);
        call(delete("/api/v1/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmEmail\":\"dono@lgpd.test\"}"), user("dono@lgpd.test"), 400);

        call(delete("/api/v1/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmEmail\":\"GABI@lgpd.test\",\"password\":\"senha-forte-123\"}"), gabi, 204);

        for (String table : new String[] {"app_users WHERE id", "user_settings WHERE user_id", "candidate_profiles WHERE user_id",
                "applications WHERE user_id", "user_feedback WHERE user_id", "user_job_states WHERE user_id",
                "user_job_matches WHERE user_id", "job_matches WHERE user_id", "notifications WHERE user_id",
                "ai_analyses WHERE user_id"}) {
            assertThat(count("SELECT COUNT(*) FROM " + table + " = ?", gabiId)).as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity_id = ? AND details LIKE '%gabi%'",
                Long.class, gabiId.toString())).isZero();

        call(get("/api/v1/me"), gabi, 401);
        assertThat(count("SELECT COUNT(*) FROM app_users WHERE id = ?", gabiId)).isZero();

        assertThat(count("SELECT COUNT(*) FROM applications WHERE user_id = ?", hugoId)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM ai_analyses WHERE user_id = ?", hugoId)).isEqualTo(1);
        assertThat(call(get("/api/v1/jobs/" + vaga.getId()), hugo, 200).path("favorite").asBoolean()).isTrue();
        assertThat(jobs.findById(vaga.getId())).isPresent();

        register("gabi@lgpd.test");
        assertThat(call(get("/api/v1/me"), gabi, 200).path("id").asText()).isNotEqualTo(gabiId.toString());
    }
}
