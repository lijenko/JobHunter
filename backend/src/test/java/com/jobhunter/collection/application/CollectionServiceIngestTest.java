package com.jobhunter.collection.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.application.JobClosureService;
import com.jobhunter.job.application.JobInfoExtractor;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.application.JobRetentionProperties;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.JobStatus;
import com.jobhunter.job.infrastructure.JobPostingVersionRepository;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.JobEvaluationService;
import com.jobhunter.matching.application.MatchProfileProperties;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.matching.application.PrioritySearchMatcher;
import com.jobhunter.matching.application.PrioritySearchProperties;
import com.jobhunter.matching.application.ScoringWeights;
import com.jobhunter.matching.infrastructure.JobMatchRepository;
import com.jobhunter.notification.application.NotificationTemplates;
import com.jobhunter.profile.application.CandidateProfileService;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Pipeline de coleta com um coletor falso (sem rede): avaliação, versões e encerramento. */
@DataJpaTest
@Import({CollectionService.class, CollectorFactory.class, JobNormalizer.class, JobInfoExtractor.class,
        NotificationTemplates.class, PrioritySearchMatcher.class, JobEvaluationService.class,
        CandidateProfileService.class, AuditService.class, JobClosureService.class,
        com.jobhunter.preferences.application.UserSettingsService.class,
        com.jobhunter.account.application.AccountService.class,
        com.jobhunter.personalization.application.PersonalizationService.class,
        com.jobhunter.notification.application.JobAlertService.class,
        com.jobhunter.notification.application.NotificationChannels.class,
        com.jobhunter.notification.infrastructure.telegram.TelegramClient.class,
        com.jobhunter.shared.mail.MailService.class,
        com.jobhunter.feedback.application.FeedbackLearning.class,
        com.jobhunter.salary.application.SalaryEstimator.class,
        CollectionServiceIngestTest.TestBeans.class})
@org.springframework.boot.context.properties.EnableConfigurationProperties(com.jobhunter.shared.mail.MailProperties.class)
class CollectionServiceIngestTest {

    @org.springframework.boot.test.mock.mockito.MockBean
    com.jobhunter.ai.application.AiAlertGate aiAlertGate;

    private static final String JAVA_DESCRIPTION = "Vaga para pessoa desenvolvedora júnior. Atuará no desenvolvimento "
            + "de APIs REST com Java, Spring Boot, PostgreSQL, Docker e AWS, com pipelines CI/CD no GitHub Actions. "
            + "Modelo híbrido em São Paulo.";

    @TestConfiguration
    @EnableConfigurationProperties({JobRetentionProperties.class, PrioritySearchProperties.class,
            MatchProfileProperties.class, ScoringWeights.class,
            com.jobhunter.notification.infrastructure.telegram.TelegramProperties.class})
    static class TestBeans {
        @Bean
        FakeCollector fakeCollector() {
            return new FakeCollector();
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        MatchingService matchingService(CandidateProfileService profiles, ScoringWeights weights) {
            return new MatchingService(profiles, weights);
        }
    }

    static class FakeCollector implements JobCollector {
        final List<ExternalJob> jobs = new ArrayList<>();

        @Override
        public boolean supports(JobSource source) {
            return true;
        }

        @Override
        public CollectionResult collect(JobSource source) {
            return CollectionResult.success(source.getId(), Instant.now(), List.copyOf(jobs));
        }
    }

    @Autowired CollectionService collectionService;
    @Autowired JobClosureService closureService;
    @Autowired FakeCollector collector;
    @Autowired JobRepository jobs;
    @Autowired JobMatchRepository matches;
    @Autowired JobPostingVersionRepository versions;
    @Autowired CompanyRepository companies;
    @Autowired JobSourceRepository sources;
    @Autowired com.jobhunter.account.application.AccountService accounts;
    @Autowired com.jobhunter.personalization.infrastructure.UserJobMatchRepository userMatches;

    private JobSource greenhouse;
    private JobSource linkedin;

    private java.util.UUID owner;

    @BeforeEach
    void setUp() {
        owner = accounts.owner().getId();
        Company company = companies.save(new Company("Empresa Teste", "empresa-teste", "TECH", 3, null));
        greenhouse = sources.save(new JobSource(company.getId(), "Teste Greenhouse", SourceType.GREENHOUSE,
                "https://example.com/gh", 900));
        linkedin = sources.save(new JobSource(company.getId(), "Teste LinkedIn", SourceType.LINKEDIN,
                "https://example.com/li", 900));
        collector.jobs.clear();
    }

    private ExternalJob external(String id, String title, String description) {
        return new ExternalJob(id, title, description, "São Paulo, SP", "https://example.com/apply/" + id,
                "https://example.com/apply/" + id, Instant.now().minus(Duration.ofDays(1)));
    }

    private Job only() {
        assertThat(jobs.findAll()).hasSize(1);
        return jobs.findAll().get(0);
    }

    @Test
    void vagaNovaRecebeAvaliacaoCompletaEHistorico() {
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collector.jobs.add(external("2", "Vendedor Externo", "Vendas de produtos no varejo."));

        collectionService.collectSource(greenhouse);

        Job job = only();
        assertThat(job.getTitle()).isEqualTo("Desenvolvedor Java Júnior");
        assertThat(job.getCareerTrack()).isNotNull();
        // Avaliação do usuário materializada (score com o perfil dele) + histórico
        var match = userMatches.findByUserIdAndJobId(owner, job.getId()).orElseThrow();
        assertThat(match.getScore()).isGreaterThanOrEqualTo(60);
        assertThat(match.getDevsecopsScore()).isNotNull();
        assertThat(match.isVisible()).isTrue();
        assertThat(matches.findByUserIdAndJobIdOrderByCreatedAtDesc(owner, job.getId())).hasSize(1);
    }

    @Test
    void mudancaNaMesmaFonteGuardaVersaoAnterior() {
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);

        collector.jobs.clear();
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION + " Inglês intermediário."));
        collectionService.collectSource(greenhouse);

        Job job = only();
        assertThat(job.getDescription()).endsWith("Inglês intermediário.");
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId()))
                .singleElement()
                .satisfies(v -> assertThat(v.getDescription()).isEqualTo(JAVA_DESCRIPTION));
    }

    @Test
    void outraFonteDaMesmaVagaNaoSobrescreveConteudo() {
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);

        collector.jobs.clear();
        collector.jobs.add(external("li-9", "Desenvolvedor Java Júnior", "Resumo curto do agregador."));
        collectionService.collectSource(linkedin);

        Job job = only();
        assertThat(job.getDescription()).isEqualTo(JAVA_DESCRIPTION);
        assertThat(versions.findAll()).isEmpty();
    }

    @Test
    void feedCompletoEncerraVagaAusenteEReabreQuandoVolta() {
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collector.jobs.add(external("2", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);
        assertThat(jobs.findAll()).hasSize(2);

        collector.jobs.removeIf(j -> j.externalId().equals("2"));
        collectionService.collectSource(greenhouse);
        Job closed = jobs.findBySourceIdAndExternalId(greenhouse.getId(), "2").orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(closed.getClosedAt()).isNotNull();

        collector.jobs.add(external("2", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);
        assertThat(jobs.findBySourceIdAndExternalId(greenhouse.getId(), "2").orElseThrow().getStatus())
                .isEqualTo(JobStatus.REPUBLISHED);
    }

    @Test
    void feedVazioNaoEncerraNada() {
        collector.jobs.add(external("1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);

        collector.jobs.clear();
        collectionService.collectSource(greenhouse);

        assertThat(only().getStatus()).isEqualTo(JobStatus.OPEN);
    }

    @Test
    void fonteDeBuscaNaoEncerraNaColetaMasSimPorInatividade() {
        collector.jobs.add(external("li-1", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(linkedin);

        collector.jobs.clear();
        collector.jobs.add(external("li-2", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(linkedin);
        assertThat(jobs.findBySourceIdAndExternalId(linkedin.getId(), "li-1").orElseThrow().getStatus())
                .isEqualTo(JobStatus.OPEN);

        assertThat(closureService.closeStaleJobs(Instant.now().plus(Duration.ofDays(22)))).isEqualTo(2);
        assertThat(jobs.findAll()).allSatisfy(j -> assertThat(j.getStatus()).isEqualTo(JobStatus.CLOSED));
    }
}
