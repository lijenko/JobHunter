package com.jobhunter.shared.config;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Seed inicial: empresas com fontes estruturadas (Greenhouse/Lever) e
 * fontes agregadoras (Gupy, LinkedIn, Vagas.com) com buscas por palavra-chave.
 * Idempotente: cria somente o que ainda não existe.
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedData(CompanyRepository companyRepository, JobSourceRepository sourceRepository) {
        return args -> {
            // ── Empresas com página de carreira estruturada ──────────────────
            Company nubank = ensureCompany(companyRepository, "Nubank", "nubank", "FINTECH", 1,
                    "https://international.nubank.com.br/careers/");
            ensureSource(sourceRepository, nubank, "Nubank Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/nubank/jobs?content=true");

            Company quintoAndar = ensureCompany(companyRepository, "QuintoAndar", "quintoandar", "TECH", 1,
                    "https://carreiras.quintoandar.com.br/");
            ensureSource(sourceRepository, quintoAndar, "QuintoAndar Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/quintoandar/jobs?content=true");

            Company cloudwalk = ensureCompany(companyRepository, "CloudWalk", "cloudwalk", "FINTECH", 2,
                    "https://cloudwalk.io/jobs");
            ensureSource(sourceRepository, cloudwalk, "CloudWalk Lever", SourceType.LEVER,
                    "https://api.lever.co/v0/postings/cloudwalk?mode=json");

            Company wellhub = ensureCompany(companyRepository, "Wellhub (Gympass)", "wellhub", "TECH", 2,
                    "https://wellhub.com/en/careers/");
            ensureSource(sourceRepository, wellhub, "Gympass Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/gympass/jobs?content=true");

            // ── Agregadores: buscas por palavra-chave em todo o mercado ──────
            Company gupy = ensureCompany(companyRepository, "Gupy (busca)", "gupy-busca", "AGGREGATOR", 2,
                    "https://portal.gupy.io/");
            ensureSource(sourceRepository, gupy, "Gupy: desenvolvedor junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=desenvolvedor%20junior&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: desenvolvedor backend", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=desenvolvedor%20backend&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee tecnologia", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20tecnologia&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: software engineer", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=software%20engineer&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: devops", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=devops&limit=100&offset=0");

            Company linkedin = ensureCompany(companyRepository, "LinkedIn (busca)", "linkedin-busca", "AGGREGATOR", 2,
                    "https://www.linkedin.com/jobs/");
            ensureSource(sourceRepository, linkedin, "LinkedIn: desenvolvedor junior BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=desenvolvedor%20junior&location=Brazil&f_TPR=r604800&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: software engineer junior BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=software%20engineer%20junior&location=Brazil&f_TPR=r604800&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: trainee tecnologia BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=trainee%20tecnologia&location=Brazil&f_TPR=r604800&start=0");

            Company vagas = ensureCompany(companyRepository, "Vagas.com (busca)", "vagas-com-busca", "AGGREGATOR", 2,
                    "https://www.vagas.com.br/");
            ensureSource(sourceRepository, vagas, "Vagas.com: desenvolvedor junior", SourceType.VAGAS_COM,
                    "https://www.vagas.com.br/vagas-de-desenvolvedor-junior");
            ensureSource(sourceRepository, vagas, "Vagas.com: trainee ti", SourceType.VAGAS_COM,
                    "https://www.vagas.com.br/vagas-de-trainee-ti");

            // ── Bancos/fintechs com Workday ──────────────────────────────────
            Company santander = ensureCompany(companyRepository, "Santander", "santander", "BANK", 1,
                    "https://santander.wd3.myworkdayjobs.com/SantanderCareers");
            ensureSourceWithConfig(sourceRepository, santander, "Santander Workday: tecnologia", SourceType.WORKDAY,
                    "https://santander.wd3.myworkdayjobs.com/wday/cxs/santander/SantanderCareers/jobs", "tecnologia");
            ensureSourceWithConfig(sourceRepository, santander, "Santander Workday: desenvolvedor", SourceType.WORKDAY,
                    "https://santander.wd3.myworkdayjobs.com/wday/cxs/santander/SantanderCareers/jobs", "desenvolvedor");

            // ── InfoJobs e oTrainee (HTML genérico) ──────────────────────────
            Company infojobs = ensureCompany(companyRepository, "InfoJobs (busca)", "infojobs-busca", "AGGREGATOR", 2,
                    "https://www.infojobs.com.br/");
            ensureSourceWithConfig(sourceRepository, infojobs, "InfoJobs: desenvolvedor junior", SourceType.HTML,
                    "https://www.infojobs.com.br/empregos.aspx?palabra=desenvolvedor+junior", "/vaga-de-");
            ensureSourceWithConfig(sourceRepository, infojobs, "InfoJobs: trainee tecnologia", SourceType.HTML,
                    "https://www.infojobs.com.br/empregos.aspx?palabra=trainee+tecnologia", "/vaga-de-");

            Company otrainee = ensureCompany(companyRepository, "oTrainee (busca)", "otrainee-busca", "AGGREGATOR", 2,
                    "https://otrainee.com.br/");
            ensureSourceWithConfig(sourceRepository, otrainee, "oTrainee: vagas de trainee", SourceType.HTML,
                    "https://otrainee.com.br/vagas", "vaga");

            // ── Buscas extras com foco em banco/fintech e tecnologia ─────────
            ensureSource(sourceRepository, gupy, "Gupy: analista de tecnologia junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=analista%20de%20tecnologia%20junior&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: java junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=java&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: qa junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=qa%20junior&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: java junior BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=java%20junior&location=Brazil&f_TPR=r604800&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: fintech desenvolvedor BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=fintech%20desenvolvedor&location=Brazil&f_TPR=r604800&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: banco tecnologia junior BR (7 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=banco%20tecnologia%20junior&location=Brazil&f_TPR=r604800&start=0");

            log.info("Seed concluído: {} empresas e {} fontes.",
                    companyRepository.count(), sourceRepository.count());
        };
    }

    private Company ensureCompany(CompanyRepository repository, String name, String slug,
                                  String category, int priority, String careersUrl) {
        return repository.findBySlug(slug)
                .orElseGet(() -> repository.save(new Company(name, slug, category, priority, careersUrl)));
    }

    private void ensureSource(JobSourceRepository repository, Company company, String name,
                              SourceType type, String endpointUrl) {
        ensureSourceWithConfig(repository, company, name, type, endpointUrl, null);
    }

    private void ensureSourceWithConfig(JobSourceRepository repository, Company company, String name,
                                        SourceType type, String endpointUrl, String configuration) {
        var existing = repository.findByCompanyId(company.getId()).stream()
                .filter(s -> s.getName().equals(name))
                .findFirst();
        if (existing.isEmpty()) {
            JobSource source = new JobSource(company.getId(), name, type, endpointUrl, 900);
            source.setConfiguration(configuration);
            repository.save(source);
            log.info("Fonte criada: {}", name);
        } else if (!existing.get().getEndpointUrl().equals(endpointUrl)) {
            JobSource source = existing.get();
            source.setEndpointUrl(endpointUrl);
            source.setConfiguration(configuration);
            source.setNextRunAt(java.time.Instant.now());
            repository.save(source);
            log.info("Fonte atualizada (novo endpoint): {}", name);
        }
    }
}

