package com.jobhunter.shared.config;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.collection.infrastructure.scheduler.CollectionScheduler;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Limpeza de cópias no startup: mesmo link (fontes HTML) e mesmo id externo no mesmo site. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cleanup;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "job-hunter.notifications.telegram.enabled=false",
        "job-hunter.security.username=dono@test",
        "spring.web.resources.static-locations=classpath:/static/"
})
class DuplicateJobCleanupTest {

    @MockBean CollectionScheduler collectionScheduler;

    @Autowired @Qualifier("cleanupDuplicates") CommandLineRunner cleanup;
    @Autowired JobRepository jobs;
    @Autowired JobSourceRepository sources;
    @Autowired CompanyRepository companies;
    @Autowired UserJobStateRepository states;
    @Autowired AccountService accounts;

    private Company company(String name, String slug, String category) {
        return companies.save(new Company(name, slug, category, 3, null));
    }

    private JobSource source(Company company, String name, SourceType type) {
        return sources.save(new JobSource(company.getId(), name, type, "https://example.com/" + UUID.randomUUID(), 900));
    }

    private Job job(Company company, JobSource source, String externalId, String title, String url) throws Exception {
        Job job = new Job(company.getId(), source.getId(), externalId, title, url,
                UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setLocation("Brasil");
        Thread.sleep(5); // firstSeenAt distinto: a limpeza decide pela ordem de descoberta
        return jobs.save(job);
    }

    @Test
    void removeCopiasPeloMesmoLinkEPeloMesmoIdExternoPreservandoOEstadoDoUsuario() throws Exception {
        UUID owner = accounts.owner().getId();

        // Fonte HTML: o título (texto do cartão com contagem regressiva) mudava a cada dia
        Company aggregator = company("Trainees (busca)", "trainees-busca-teste", "AGGREGATOR");
        JobSource html = source(aggregator, "Trainees: vagas", SourceType.HTML);
        String link = "https://example.com/2026/10/19/trainee-teste-2027/";
        Job primeira = job(aggregator, html, null, "Empresa Teste Fecha em 8 dias", link);
        Job segunda = job(aggregator, html, null, "Empresa Teste Fecha em 7 dias", link);
        Job terceira = job(aggregator, html, null, "Empresa Teste Último dia", link);
        Job outroLink = job(aggregator, html, null, "Empresa Teste Fecha em 8 dias",
                "https://example.com/2026/10/20/outro-programa-2027/");

        // Mesmo anúncio do LinkedIn visto por duas buscas, com título editado e outro nome de empresa
        Company linkedin = company("LinkedIn (busca teste)", "linkedin-busca-teste", "AGGREGATOR");
        Company empresaA = company("Empresa A", "empresa-a-teste", "DISCOVERED");
        Company empresaB = company("Empresa A Pagamentos", "empresa-a-pagamentos-teste", "DISCOVERED");
        JobSource buscaUm = source(linkedin, "LinkedIn: busca um", SourceType.LINKEDIN);
        JobSource buscaDois = source(linkedin, "LinkedIn: busca dois", SourceType.LINKEDIN);
        Job tituloAntigo = job(empresaA, buscaUm, "li-9", "Analista de Processos Jr", "https://example.com/li/antigo-9");
        Job tituloAtual = job(empresaB, buscaDois, "li-9", "Engenheiro de IA Trainee", "https://example.com/li/atual-9");
        UserJobState favorita = new UserJobState(owner, tituloAntigo.getId());
        favorita.setFavorite(true);
        states.save(favorita);

        // ATS por empresa: o mesmo número de vaga em empresas diferentes NÃO é a mesma vaga
        JobSource quadroA = source(empresaA, "Empresa A Greenhouse", SourceType.GREENHOUSE);
        JobSource quadroB = source(empresaB, "Empresa B Greenhouse", SourceType.GREENHOUSE);
        Job atsA = job(empresaA, quadroA, "100", "Desenvolvedor Backend", "https://example.com/gh/a/100");
        Job atsB = job(empresaB, quadroB, "100", "Analista de Dados", "https://example.com/gh/b/100");

        cleanup.run();

        assertThat(jobs.findAll()).extracting(Job::getId).containsExactlyInAnyOrder(
                primeira.getId(), outroLink.getId(), tituloAtual.getId(), atsA.getId(), atsB.getId());
        assertThat(jobs.findAll()).extracting(Job::getId).doesNotContain(segunda.getId(), terceira.getId(), tituloAntigo.getId());
        // A favorita da cópia removida passa para a vaga mantida
        assertThat(states.findByUserIdAndJobId(owner, tituloAtual.getId())).get()
                .extracting(UserJobState::isFavorite).isEqualTo(true);

        // Rodar de novo não remove mais nada
        cleanup.run();
        assertThat(jobs.findAll()).hasSize(5);
    }
}

