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
import com.jobhunter.notification.application.DigestService;
import com.jobhunter.notification.application.NotificationChannels;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.personalization.application.PersonalizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Etapa 3: radar (janela, já vistas), detalhe da vaga, clique no link oficial e resumo diário por usuário. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:radar;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=dono@test",
        "spring.web.resources.static-locations=classpath:/static/"
})
class RadarAndDigestTest {

    @TestConfiguration
    static class SyncAsync {
        @Bean(name = "taskExecutor")
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @MockBean CollectionScheduler collectionScheduler;
    @MockBean NotificationChannels channels;

    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired JobRepository jobs;
    @Autowired CompanyRepository companies;
    @Autowired JobEvaluationService evaluation;
    @Autowired PersonalizationService personalization;
    @Autowired DigestService digest;
    @Autowired NotificationRepository notifications;
    @Autowired com.jobhunter.feedback.application.FeedbackRecompute recompute;
    @Autowired com.jobhunter.salary.application.SalaryEstimator salaries;
    @Autowired com.jobhunter.notification.application.NotificationTemplates templates;
    @Autowired org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler scheduler;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .defaultRequest(get("/").with(csrf())).build();
    }

    private static String settings(boolean digestEnabled, int digestHour) {
        return """
                {"seniorities":["JUNIOR"],"includeUnknownSeniority":false,
                 "workModes":["REMOTE","HYBRID","ONSITE"],"includeUnknownWorkMode":true,
                 "onsiteLocations":[],"includeMetroRegion":true,"remoteScope":"BRAZIL","eligibleGroups":[],
                 "tracks":["DEVSECOPS","APPSEC","SRE","PLATFORM","DEVOPS","CLOUD","INFRASTRUCTURE","BACKEND","QA","DATA",
                           "SOFTWARE","TECH_PROGRAM","OTHER_TECH","UNKNOWN"],
                 "hideOperational":false,"minScore":0,"excludedKeywords":[],"excludedCompanies":[],
                 "sensitiveDataConsent":false,"digestEnabled":%s,"digestHour":%d}
                """.formatted(digestEnabled, digestHour);
    }

    private JsonNode call(MockHttpServletRequestBuilder request, RequestPostProcessor who, int expected) throws Exception {
        String body = mvc.perform(request.with(who)).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return body.isBlank() ? null : json.readTree(body);
    }

    private Job job(String title, Instant publishedAt) {
        return job(companies.findBySlug("nubank").orElseThrow(), title, publishedAt);
    }

    private Job job(Company company, String title, Instant publishedAt) {
        Job job = new Job(company.getId(), UUID.randomUUID(), UUID.randomUUID().toString(), title,
                "https://example.com/" + UUID.randomUUID(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setDescription("APIs REST com Java, Spring Boot, Docker e AWS.");
        job.setLocation("São Paulo, SP");
        job.setSeniority(Seniority.JUNIOR);
        job.setWorkMode(WorkMode.REMOTE);
        job.setPublishedAt(publishedAt);
        evaluation.analyze(job, company);
        Job saved = jobs.save(job);
        personalization.evaluateForAllUsers(saved, company);
        return saved;
    }

    private static List<String> ids(JsonNode list) {
        return list.findValuesAsText("id");
    }

    @Test
    void radarRespeitaJanelaEVagasJaVistas() throws Exception {
        RequestPostProcessor ana = user("ana-radar@test");
        RequestPostProcessor bruno = user("bruno-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), ana, 200);
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), bruno, 200);

        Job hoje = job("Desenvolvedor Java Júnior (publicada hoje)", Instant.now());
        Job antiga = job("Desenvolvedor Java Júnior (publicada há 2 dias)", Instant.now().minus(Duration.ofDays(2)));

        assertThat(ids(call(get("/api/v1/jobs/radar"), ana, 200))).contains(hoje.getId().toString(), antiga.getId().toString());
        assertThat(ids(call(get("/api/v1/jobs/radar?window=PUBLISHED_TODAY"), ana, 200)))
                .contains(hoje.getId().toString()).doesNotContain(antiga.getId().toString());
        assertThat(ids(call(get("/api/v1/jobs/radar?window=COLLECTED_TODAY"), ana, 200)))
                .contains(hoje.getId().toString(), antiga.getId().toString());

        // Abrir a vaga marca como vista só para quem abriu
        assertThat(call(post("/api/v1/jobs/" + hoje.getId() + "/seen"), ana, 200).path("seenAt").isNull()).isFalse();
        assertThat(ids(call(get("/api/v1/jobs/radar?unseenOnly=true"), ana, 200))).doesNotContain(hoje.getId().toString());
        assertThat(ids(call(get("/api/v1/jobs/radar?unseenOnly=true"), bruno, 200))).contains(hoje.getId().toString());

        // Clique no link oficial
        JsonNode clicked = call(post("/api/v1/jobs/" + antiga.getId() + "/apply-click"), ana, 200);
        assertThat(clicked.path("applyClickedAt").isNull()).isFalse();
        assertThat(clicked.path("seenAt").isNull()).isFalse();
        assertThat(call(get("/api/v1/jobs/" + antiga.getId()), bruno, 200).path("applyClickedAt").isNull()).isTrue();

        // O LinkedIn informa só o dia: as vagas já guardadas têm a data à meia-noite UTC (21h da véspera no
        // Brasil) e nunca entravam em "Publicadas hoje"
        java.time.LocalDate diaNoBrasil = java.time.LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        Job soODiaHoje = job("Desenvolvedor Java Júnior (só o dia: hoje)",
                diaNoBrasil.atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        Job soODiaOntem = job("Desenvolvedor Java Júnior (só o dia: ontem)",
                diaNoBrasil.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        assertThat(ids(call(get("/api/v1/jobs/radar?window=PUBLISHED_TODAY&limit=50"), bruno, 200)))
                .contains(hoje.getId().toString(), soODiaHoje.getId().toString())
                .doesNotContain(antiga.getId().toString(), soODiaOntem.getId().toString());
    }

    @Test
    void detalheTrazDescricaoAvaliacaoERotulo() throws Exception {
        RequestPostProcessor carla = user("carla-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), carla, 200);
        Job vaga = job("Engenheiro de Software Júnior", Instant.now());

        JsonNode detail = call(get("/api/v1/jobs/" + vaga.getId() + "/detail"), carla, 200);
        assertThat(detail.path("description").asText()).contains("Spring Boot");
        assertThat(detail.path("evaluation").path("criteria").isArray()).isTrue();
        assertThat(detail.path("job").path("id").asText()).isEqualTo(vaga.getId().toString());
        assertThat(detail.path("feedbackLabel").isNull()).isTrue();

        call(put("/api/v1/jobs/" + vaga.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"label\":\"RELEVANT\"}"), carla, 200);
        assertThat(call(get("/api/v1/jobs/" + vaga.getId() + "/detail"), carla, 200).path("feedbackLabel").asText())
                .isEqualTo("RELEVANT");
    }

    @Test
    void tarefasAgendadasRodamEmParalelo() {
        // Com 1 thread (padrão do Spring), a coleta travava a leitura da IA, os alertas e o resumo diário
        assertThat(scheduler.getPoolSize()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void estimativaSalarialNoDetalheNaListaENoAlerta() throws Exception {
        RequestPostProcessor ivo = user("ivo-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), ivo, 200);
        Company company = companies.findBySlug("nubank").orElseThrow();
        for (int v : new int[] {3600, 4000, 4400}) {
            Job paid = job("Desenvolvedor Java Júnior R$ " + v, Instant.now());
            paid.setSalaryInfo("R$ " + v);
            paid.setSalaryMin(v);
            paid.setSalaryMax(v);
            jobs.save(paid);
            salaries.sync(paid, company.getName());
        }
        Job semSalario = job("Desenvolvedor Java Júnior (sem salário)", Instant.now());
        assertThat(semSalario.getSalaryMin()).isNull();

        JsonNode detail = call(get("/api/v1/jobs/" + semSalario.getId() + "/detail"), ivo, 200);
        assertThat(detail.path("salary").path("status").asText()).isEqualTo("ESTIMATED");
        assertThat(detail.path("salary").path("sampleSize").asInt()).isGreaterThanOrEqualTo(3);
        assertThat(detail.path("salary").path("sources")).isNotEmpty();
        assertThat(call(get("/api/v1/jobs/" + semSalario.getId()), ivo, 200).path("salaryEstimate").asText())
                .startsWith("R$ ");

        String message = templates.newJobMessage(semSalario, company, 80, List.of());
        assertThat(message).contains("Salário não divulgado · Estimativa R$");

        // Vaga que divulga salário não recebe estimativa
        Job paga = jobs.findAll().stream().filter(j -> j.getSalaryMin() != null).findFirst().orElseThrow();
        assertThat(call(get("/api/v1/jobs/" + paga.getId() + "/detail"), ivo, 200).path("salary").path("status").asText())
                .isEqualTo("DISCLOSED");
        assertThat(templates.newJobMessage(paga, company, 80, List.of())).doesNotContain("Estimativa");
    }

    @Test
    void rankingAprendeComFeedbackRepetido() throws Exception {
        RequestPostProcessor gil = user("gil-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), gil, 200);
        Job a = job("Desenvolvedor Java Júnior A", Instant.now());
        Job b = job("Desenvolvedor Java Júnior B", Instant.now());
        Job c = job("Desenvolvedor Java Júnior C", Instant.now());
        int before = call(get("/api/v1/jobs/" + c.getId()), gil, 200).path("matchScore").asInt();

        // Um 👎 só não muda nada
        call(put("/api/v1/jobs/" + a.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"label\":\"IRRELEVANT\",\"reason\":\"CAREER\"}"), gil, 200);
        recompute.run();
        assertThat(call(get("/api/v1/jobs/" + c.getId()), gil, 200).path("matchScore").asInt()).isEqualTo(before);

        // Dois 👎 pelo mesmo motivo de carreira: a área e o tipo de trabalho passam a pesar contra
        call(put("/api/v1/jobs/" + b.getId() + "/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"label\":\"IRRELEVANT\",\"reason\":\"CAREER\"}"), gil, 200);
        recompute.run();
        JsonNode after = call(get("/api/v1/jobs/" + c.getId()), gil, 200);
        assertThat(after.path("matchScore").asInt()).isLessThan(before);
        JsonNode detail = call(get("/api/v1/jobs/" + c.getId() + "/detail"), gil, 200);
        assertThat(detail.path("evaluation").path("score").asInt()).isEqualTo(after.path("matchScore").asInt());
        assertThat(detail.path("evaluation").path("penalties").toString()).contains("pelo seu feedback");

        // A vaga rotulada não é ajustada pelo próprio rótulo (sobra um sinal só)
        assertThat(call(get("/api/v1/jobs/" + a.getId() + "/detail"), gil, 200).path("evaluation").path("penalties")
                .toString()).doesNotContain("pelo seu feedback");

        JsonNode learned = call(get("/api/v1/feedback/learned"), gil, 200);
        assertThat(learned.findValuesAsText("points")).anyMatch(p -> Integer.parseInt(p) < 0);

        // Outro usuário não é afetado
        RequestPostProcessor hana = user("hana-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), hana, 200);
        personalization.recomputeAll();
        assertThat(call(get("/api/v1/jobs/" + c.getId()), hana, 200).path("matchScore").asInt()).isEqualTo(before);
    }

    @Test
    void reavaliacaoGeralRemoveAvaliacaoDeVagaQueSaiuDasRegras() throws Exception {
        RequestPostProcessor fabi = user("fabi-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, 8)), fabi, 200);
        UUID fabiId = UUID.fromString(call(get("/api/v1/me"), fabi, 200).path("id").asText());
        Job vaga = job("Desenvolvedor Java Júnior", Instant.now());
        assertThat(call(get("/api/v1/jobs/" + vaga.getId()), fabi, 200).path("archived").asBoolean()).isFalse();

        // A vaga muda (ou as regras de detecção mudam) e passa a ser reprovada pelas regras dela
        Job changed = jobs.findById(vaga.getId()).orElseThrow();
        changed.setTitle("Desenvolvedor Java Júnior (Preferencialmente para Mulheres)");
        jobs.save(changed);

        personalization.recomputeAll(); // antes: "No EntityManager with actual transaction" no startup

        JsonNode after = call(get("/api/v1/jobs/" + vaga.getId()), fabi, 200);
        assertThat(after.path("archived").asBoolean()).isTrue();
        assertThat(after.path("hiddenReason").asText()).contains("Mulheres");
        assertThat(fabiId).isNotNull();
    }

    @Test
    void resumoDiarioUmaVezPorDiaSemVagasJaVistas() throws Exception {
        int hour = Instant.now().atZone(ZoneId.of("America/Sao_Paulo")).getHour();
        RequestPostProcessor diego = user("diego-radar@test");
        RequestPostProcessor elisa = user("elisa-radar@test");
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(true, hour)), diego, 200);
        call(put("/api/v1/settings").contentType(MediaType.APPLICATION_JSON).content(settings(false, hour)), elisa, 200);
        JsonNode view = call(get("/api/v1/settings"), diego, 200);
        assertThat(view.path("digestEnabled").asBoolean()).isTrue();
        assertThat(view.path("digestHour").asInt()).isEqualTo(hour);
        UUID diegoId = UUID.fromString(call(get("/api/v1/me"), diego, 200).path("id").asText());
        UUID elisaId = UUID.fromString(call(get("/api/v1/me"), elisa, 200).path("id").asText());
        // Sem Telegram, o resumo vai por e-mail
        when(channels.digestChannel(any())).thenReturn(NotificationChannels.EMAIL);

        Job vista = job("Analista DevOps Júnior (já vista)", Instant.now());
        Job nova = job("SRE Júnior (nova no resumo)", Instant.now());
        call(post("/api/v1/jobs/" + vista.getId() + "/seen"), diego, 200);

        digest.sendDue(Instant.now());

        List<Notification> diegoDigests = notifications.findAll().stream()
                .filter(n -> diegoId.equals(n.getUserId()) && "DIGEST".equals(n.getKind())).toList();
        assertThat(diegoDigests).hasSize(1);
        assertThat(diegoDigests.get(0).getMessage()).contains(nova.getTitle()).doesNotContain(vista.getTitle())
                .contains("/app/#/radar");
        assertThat(diegoDigests.get(0).getJobId()).isNull();
        assertThat(diegoDigests.get(0).getChannel()).isEqualTo(NotificationChannels.EMAIL);
        assertThat(notifications.findAll()).noneMatch(n -> elisaId.equals(n.getUserId()) && "DIGEST".equals(n.getKind()));

        // Mesmo dia: não repete
        digest.sendDue(Instant.now());
        assertThat(notifications.findAll().stream()
                .filter(n -> diegoId.equals(n.getUserId()) && "DIGEST".equals(n.getKind()))).hasSize(1);
    }
}
