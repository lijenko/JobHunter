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
        com.jobhunter.company.application.CompanyClassifier.class,
        com.jobhunter.shared.http.HostRateLimiter.class,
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

    // ── Deduplicação ──

    /** Fonte HTML de um agregador: o anúncio não traz id externo nem a empresa real. */
    private JobSource aggregatorSource(String name) {
        Company aggregator = companies.findBySlug("agregador-teste").orElseGet(() ->
                companies.save(new Company("Agregador (busca)", "agregador-teste", "AGGREGATOR", 2, null)));
        return sources.save(new JobSource(aggregator.getId(), name, SourceType.HTML, "https://example.com/" + name, 900));
    }

    private ExternalJob htmlJob(String title, String url) {
        return new ExternalJob(null, title, JAVA_DESCRIPTION, "Brasil", url, url, null, null);
    }

    @Test
    void fonteSemIdExternoGuardaVagasDiferentesDaMesmaCategoriaDeTitulo() {
        JobSource busca = aggregatorSource("busca-dev");
        // "Desenvolvedor ..." normaliza para a mesma categoria (Software Engineer): antes só a primeira era guardada
        collector.jobs.add(htmlJob("Desenvolvedor Java Júnior", "https://example.com/vaga-de-java__1.aspx"));
        collector.jobs.add(htmlJob("Desenvolvedor PHP Júnior", "https://example.com/vaga-de-php__2.aspx"));
        // Mesmo título em outro link: no agregador é a vaga de outra empresa
        collector.jobs.add(htmlJob("Desenvolvedor Java Júnior", "https://example.com/vaga-de-java__3.aspx"));

        collectionService.collectSource(busca);
        collectionService.collectSource(busca); // repetir a coleta não duplica

        assertThat(jobs.findAll()).extracting(Job::getApplyUrl).containsExactlyInAnyOrder(
                "https://example.com/vaga-de-java__1.aspx",
                "https://example.com/vaga-de-php__2.aspx",
                "https://example.com/vaga-de-java__3.aspx");
    }

    @Test
    void mesmoLinkComTituloQueMudaNaoCriaOutraVaga() {
        JobSource lista = aggregatorSource("trainees");
        JobSource home = aggregatorSource("home");
        String url = "https://example.com/2026/11/16/trainee-tecnologia-2027/";
        // Texto do cartão com contagem regressiva: muda a cada dia
        collector.jobs.add(htmlJob("Trainee Tecnologia 2027 Fecha em 8 dias", url));
        collectionService.collectSource(lista);
        collector.jobs.clear();
        collector.jobs.add(htmlJob("Trainee Tecnologia 2027 Fecha em 7 dias", url));
        collectionService.collectSource(lista);
        // Outra busca do mesmo site lista o mesmo link, já com o título lido na página da vaga
        collector.jobs.clear();
        collector.jobs.add(htmlJob("Programa Trainee Tecnologia 2027", url));
        collectionService.collectSource(home);

        Job job = only();
        assertThat(job.getTitle()).isEqualTo("Programa Trainee Tecnologia 2027");
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId())).hasSize(2);
    }

    @Test
    void mesmoIdExternoEmOutraBuscaDoMesmoSiteNaoCriaOutraVaga() {
        JobSource outraBusca = sources.save(new JobSource(linkedin.getCompanyId(), "Teste LinkedIn 2",
                SourceType.LINKEDIN, "https://example.com/li2", 900));
        collector.jobs.add(new ExternalJob("li-7", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION, "São Paulo, SP",
                "https://example.com/jobs/desenvolvedor-java-junior-7", "https://example.com/jobs/desenvolvedor-java-junior-7",
                Instant.now(), "Empresa Um"));
        collectionService.collectSource(linkedin);

        // O anunciante editou o título; a outra busca mostra outro local e outro nome de empresa
        collector.jobs.clear();
        collector.jobs.add(new ExternalJob("li-7", "Desenvolvedor Java Júnior - Pagamentos", null, "Curitiba, PR",
                "https://example.com/jobs/desenvolvedor-java-junior-pagamentos-7",
                "https://example.com/jobs/desenvolvedor-java-junior-pagamentos-7", Instant.now(), "Empresa Um Pagamentos"));
        collectionService.collectSource(outraBusca);

        assertThat(only().getExternalId()).isEqualTo("li-7");
    }

    @Test
    void idExternoDeAtsSoValeDentroDaMesmaEmpresa() {
        Company outra = companies.save(new Company("Outra Empresa", "outra-empresa", "TECH", 3, null));
        JobSource outroQuadro = sources.save(new JobSource(outra.getId(), "Outro Greenhouse", SourceType.GREENHOUSE,
                "https://example.com/gh2", 900));
        collector.jobs.add(external("100", "Desenvolvedor Java Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);

        // Outra empresa pode usar o mesmo número de vaga no ATS dela
        collector.jobs.clear();
        collector.jobs.add(external("100", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(outroQuadro);

        assertThat(jobs.findAll()).hasSize(2);
    }

    @Test
    void doisAnunciosDeTituloIgualNaMesmaFonteNaoSeSobrescrevem() {
        // Duas vagas com o mesmo título no mesmo quadro (times diferentes): viram uma só, com o conteúdo da primeira
        collector.jobs.add(external("201", "Engenheiro de Software Júnior", JAVA_DESCRIPTION + " Time de pagamentos."));
        collector.jobs.add(external("202", "Engenheiro de Software Júnior", JAVA_DESCRIPTION + " Time de crédito."));

        collectionService.collectSource(greenhouse);
        collectionService.collectSource(greenhouse);
        collectionService.collectSource(greenhouse);

        Job job = only();
        assertThat(job.getExternalId()).isEqualTo("201");
        assertThat(job.getDescription()).endsWith("Time de pagamentos.");
        // Antes, cada coleta gravava duas versões (um anúncio sobrescrevia o outro)
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId())).isEmpty();
    }

    @Test
    void vagaFundidaContinuaAbertaEnquantoUmDosAnunciosEstiverNoQuadro() {
        collector.jobs.add(external("301", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collector.jobs.add(external("302", "Engenheiro de Software Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);

        // O primeiro anúncio sai do quadro; o segundo, fundido na mesma vaga, continua publicado
        collector.jobs.removeIf(j -> j.externalId().equals("301"));
        collectionService.collectSource(greenhouse);
        assertThat(only().isOpen()).isTrue();

        // Nenhum dos dois no quadro: aí sim a vaga é encerrada
        collector.jobs.clear();
        collector.jobs.add(external("999", "Analista de QA Júnior", JAVA_DESCRIPTION));
        collectionService.collectSource(greenhouse);
        assertThat(jobs.findBySourceIdAndExternalId(greenhouse.getId(), "301").orElseThrow().getStatus())
                .isEqualTo(JobStatus.CLOSED);
    }

    private ExternalJob posting(String id, String title, int daysAgo) {
        return new ExternalJob(id, title, JAVA_DESCRIPTION, "São Paulo, SP", "https://example.com/vaga/" + id,
                "https://example.com/vaga/" + id, Instant.now().minus(Duration.ofDays(daysAgo)), "Empresa Repost");
    }

    @Test
    void republicacaoComNovoCodigoNaoCriaOutraVagaEPassaAApontarParaOAnuncioNovo() {
        collector.jobs.add(posting("li-501", "Desenvolvedor Java Júnior - Trabalho Remoto | REF#308181", 5));
        collectionService.collectSource(linkedin);

        // A empresa republica a mesma vaga com outro código e tira a antiga do ar
        collector.jobs.clear();
        collector.jobs.add(posting("li-502", "Desenvolvedor Java Júnior - Trabalho Remoto | REF#309348", 1));
        collectionService.collectSource(linkedin);

        Job job = only();
        assertThat(job.getExternalId()).isEqualTo("li-502");
        assertThat(job.getApplyUrl()).isEqualTo("https://example.com/vaga/li-502");
    }

    @Test
    void doisAnunciosComCodigosDiferentesNaMesmaColetaViramUmaVagaSemAlternar() {
        collector.jobs.add(posting("li-601", "8385 - Desenvolvedor Java Júnior", 5));
        collector.jobs.add(posting("li-602", "8390 - Desenvolvedor Java Júnior", 1));

        collectionService.collectSource(linkedin);
        collectionService.collectSource(linkedin);

        Job job = only();
        assertThat(job.getExternalId()).isEqualTo("li-601");
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId())).isEmpty();
    }

    private ExternalJob postingIn(String id, String title, String location) {
        return new ExternalJob(id, title, JAVA_DESCRIPTION, location, "https://example.com/vaga/" + id,
                "https://example.com/vaga/" + id, Instant.now().minus(Duration.ofDays(1)), "Empresa Remota");
    }

    @Test
    void vagaRemotaAnunciadaEmVariasCidadesEUmaVagaSo() {
        // Caso real (BairesDev): a mesma vaga remota publicada em três locais, cada anúncio com um código
        collector.jobs.add(postingIn("li-701", "Desenvolvedor Java Júnior - Trabalho Remoto | REF#309100", "São Paulo, SP"));
        collector.jobs.add(postingIn("li-702", "Desenvolvedor Java Júnior - Trabalho Remoto | REF#309101", "Rio de Janeiro e Região"));
        collector.jobs.add(postingIn("li-703", "Desenvolvedor Java Júnior - Trabalho Remoto | REF#309102", "Curitiba, PR"));
        // Presencial em cidades diferentes continua sendo uma vaga por cidade
        collector.jobs.add(postingIn("li-711", "Analista de QA Júnior", "São Paulo, SP"));
        collector.jobs.add(postingIn("li-712", "Analista de QA Júnior", "Curitiba, PR"));

        collectionService.collectSource(linkedin);

        assertThat(jobs.findAll()).extracting(Job::getExternalId)
                .containsExactlyInAnyOrder("li-701", "li-711", "li-712");
    }

    @Test
    void anuncioSemDescricaoTemOTituloAtualizadoQuandoMuda() {
        JobSource site = sources.save(new JobSource(linkedin.getCompanyId(), "Site de carreiras", SourceType.HTML,
                "https://example.com/jobs", 900));
        String url = "https://example.com/jobs/backend-engineer-authentication-AbC123";
        // Fonte que só informa o título: primeiro veio o texto inteiro do cartão
        collector.jobs.add(new ExternalJob(null, "Backend Engineer Authentication Brasil, BRA Full Time Technology Apply",
                null, "Brasil", url, url, null, null));
        collectionService.collectSource(site);
        collector.jobs.clear();
        collector.jobs.add(new ExternalJob(null, "Backend Engineer – Authentication", null, "Brasil", url, url, null, null));
        collectionService.collectSource(site);

        Job job = only();
        assertThat(job.getTitle()).isEqualTo("Backend Engineer – Authentication");
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId())).hasSize(1);

        // Repetir a coleta com o mesmo título não grava outra versão
        collectionService.collectSource(site);
        assertThat(versions.findByJobIdOrderByCapturedAtDesc(job.getId())).hasSize(1);
    }
}
