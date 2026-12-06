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
 * Seed inicial: empresas com fontes estruturadas (Greenhouse, Ashby, Workday) e
 * fontes agregadoras (Gupy, LinkedIn, Vagas.com) com buscas por palavra-chave.
 * Idempotente: cria somente o que ainda não existe.
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final com.jobhunter.company.application.CompanyClassifier classifier;

    public DataSeeder(com.jobhunter.company.application.CompanyClassifier classifier) {
        this.classifier = classifier;
    }

    /**
     * oTrainee: as vagas ficam em páginas com data no path (ex.: /2026/08/12/programa-de-trainee-ambev-2026/).
     * O filtro por regex captura esses links, "details" busca a descrição e o título (h1) na página da vaga,
     * "location" garante a localização exigida pelas regras de notificação e "title=slug" tira o título do
     * link quando a página não pôde ser lida — o texto do cartão junta empresa, cursos e a contagem regressiva
     * ("Fecha em 8 dias"), que muda todo dia.
     */
    private static final String OTRAINEE_CONFIG =
            "regex:otrainee\\.com\\.br/\\d{4}/\\d{2}/\\d{2}/|details|location=Brasil|title=slug";

    /** InfoJobs: links de vaga, descrição na página da vaga, local padrão e até 3 páginas (parâmetro "Page"). */
    private static final String INFOJOBS_CONFIG = "/vaga-de-|details|location=Brasil|pages=3|pageParam=Page";

    /**
     * Fontes que deixaram de funcionar e são desativadas (conferido em 24/11/2026):
     * <ul>
     *   <li>"Nubank Greenhouse": o quadro responde 200 com zero vagas (o Nubank saiu do Greenhouse). As vagas
     *       do Nubank continuam vindo das buscas do LinkedIn (inclusive a prioritária).</li>
     *   <li>"CloudWalk Lever": HTTP 404 desde 29/10/2026 (a CloudWalk saiu do Lever; agora é lida no próprio
     *       site dela, fonte "CloudWalk: site de carreiras").</li>
     *   <li>"Gupy: … (empresa)" de BTG, C6, Inter, XP e PicPay: sempre zero vagas, porque essas empresas não
     *       publicam na Gupy. BTG, C6, Inter e XP têm quadro no Greenhouse; o Nubank, no Ashby; o PicPay usa
     *       Oracle Cloud (sem coletor) e fica com uma busca no LinkedIn.</li>
     * </ul>
     */
    private static final java.util.Set<String> RETIRED_SOURCES = java.util.Set.of(
            "Nubank Greenhouse", "CloudWalk Lever",
            "Gupy: BTG Pactual (empresa)", "Gupy: C6 Bank (empresa)", "Gupy: Banco Inter (empresa)",
            "Gupy: XP Inc (empresa)", "Gupy: PicPay (empresa)");

    @Bean
    CommandLineRunner seedData(CompanyRepository companyRepository, JobSourceRepository sourceRepository) {
        return args -> {
            // ── Empresas com página de carreira estruturada ──────────────────
            Company nubank = ensureCompany(companyRepository, "Nubank", "nubank", "FINTECH", 1,
                    "https://international.nubank.com.br/careers/");
            // O Nubank saiu do Greenhouse (quadro vazio) e publica no Ashby
            ensureSource(sourceRepository, nubank, "Nubank Ashby", SourceType.ASHBY,
                    "https://api.ashbyhq.com/posting-api/job-board/nubank");

            Company quintoAndar = ensureCompany(companyRepository, "QuintoAndar", "quintoandar", "TECH", 1,
                    "https://carreiras.quintoandar.com.br/");
            ensureSource(sourceRepository, quintoAndar, "QuintoAndar Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/quintoandar/jobs?content=true");

            // A CloudWalk saiu do Lever e lista as vagas no próprio site (/jobs/{vaga}). A página de cada vaga é
            // montada no navegador (404 para acesso direto), então não há descrição: só o título do cartão.
            Company cloudwalk = ensureCompany(companyRepository, "CloudWalk", "cloudwalk", "FINTECH", 2, "https://cloudwalk.io/jobs");
            ensureSourceWithConfig(sourceRepository, cloudwalk, "CloudWalk: site de carreiras", SourceType.HTML,
                    "https://www.cloudwalk.io/jobs", "regex:cloudwalk\\.io/jobs/[^/?#]+|location=Brasil");

            Company wellhub = ensureCompany(companyRepository, "Wellhub (Gympass)", "wellhub", "TECH", 2,
                    "https://wellhub.com/en/careers/");
            ensureSource(sourceRepository, wellhub, "Gympass Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/gympass/jobs?content=true");

            // Flash (benefícios e RH): quadro público no Lever (conferido em 02/12/2026; o "flash" do Greenhouse
            // é outra empresa, da República Dominicana)
            Company flash = ensureCompany(companyRepository, "Flash", "flash", "TECH", 1, "https://flashapp.com.br/carreiras");
            ensureSource(sourceRepository, flash, "Flash Lever", SourceType.LEVER,
                    "https://api.lever.co/v0/postings/flashapp?mode=json");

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
            ensureSource(sourceRepository, linkedin, "LinkedIn: desenvolvedor junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=desenvolvedor%20junior&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: software engineer junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=software%20engineer%20junior&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: trainee tecnologia BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=trainee%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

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

            Company accenture = ensureCompany(companyRepository, "Accenture", "accenture", "TECH", 1,
                    "https://www.accenture.com/br-pt/careers");
            ensureSourceWithConfig(sourceRepository, accenture, "Accenture Workday: trainee brazil", SourceType.WORKDAY,
                    "https://accenture.wd103.myworkdayjobs.com/wday/cxs/accenture/AccentureCareers/jobs", "trainee brazil");
            ensureSourceWithConfig(sourceRepository, accenture, "Accenture Workday: developer brazil", SourceType.WORKDAY,
                    "https://accenture.wd103.myworkdayjobs.com/wday/cxs/accenture/AccentureCareers/jobs", "developer brazil");

            // ── InfoJobs e oTrainee (HTML genérico) ──────────────────────────
            Company infojobs = ensureCompany(companyRepository, "InfoJobs (busca)", "infojobs-busca", "AGGREGATOR", 2,
                    "https://www.infojobs.com.br/");
            // InfoJobs pagina com o parâmetro "Page" (com P maiúsculo); a coleta para quando a página não traz vagas novas
            ensureSourceWithConfig(sourceRepository, infojobs, "InfoJobs: desenvolvedor junior", SourceType.HTML,
                    "https://www.infojobs.com.br/empregos.aspx?palabra=desenvolvedor+junior", INFOJOBS_CONFIG);
            ensureSourceWithConfig(sourceRepository, infojobs, "InfoJobs: trainee tecnologia", SourceType.HTML,
                    "https://www.infojobs.com.br/empregos.aspx?palabra=trainee+tecnologia", INFOJOBS_CONFIG);

            Company otrainee = ensureCompany(companyRepository, "oTrainee (busca)", "otrainee-busca", "AGGREGATOR", 2,
                    "https://otrainee.com.br/");
            // As URLs das vagas do oTrainee são posts WordPress (/2026/08/12/programa-de-trainee-ambev-2026/)
            // e NÃO contêm a palavra "vaga" — por isso o filtro precisa ser por regex de data.
            ensureSourceWithConfig(sourceRepository, otrainee, "oTrainee: vagas de trainee", SourceType.HTML,
                    "https://otrainee.com.br/vagas", OTRAINEE_CONFIG);
            ensureSourceWithConfig(sourceRepository, otrainee, "oTrainee: trainees abertos", SourceType.HTML,
                    "https://otrainee.com.br/category/trainee-abertos/", OTRAINEE_CONFIG);
            ensureSourceWithConfig(sourceRepository, otrainee, "oTrainee: home", SourceType.HTML,
                    "https://otrainee.com.br/", OTRAINEE_CONFIG);

            // ── Buscas extras com foco em banco/fintech e tecnologia ─────────
            ensureSource(sourceRepository, gupy, "Gupy: analista de tecnologia junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=analista%20de%20tecnologia%20junior&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: java junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=java&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: qa junior", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=qa%20junior&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: java junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=java%20junior&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: fintech desenvolvedor BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=fintech%20desenvolvedor&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: banco tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=banco%20tecnologia%20junior&location=Brazil&f_TPR=r1209600&start=0");

            // ── Buscas por cargo sem o termo "junior" ────────────────────────
            // Muitas vagas de entrada usam níveis numéricos ("Engenheiro(a) de Software I",
            // "SDE-I") e nunca apareciam nas buscas que exigiam a palavra "junior".
            ensureSource(sourceRepository, linkedin, "LinkedIn: engenheiro de software BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=engenheiro%20de%20software&location=Brazil&f_TPR=r1209600&start=0");
            // Nível numérico explícito: valida o caso "Engenheiro(a) de Software I" (Alura),
            // que só aparece nesta busca e a partir da 2ª página (start=10).
            ensureSource(sourceRepository, linkedin, "LinkedIn: engenheiro de software I BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=engenheiro%20de%20software%20i&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: software engineer I BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=software%20engineer%20i&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: software engineer BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=software%20engineer&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: SDE BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=software%20development%20engineer&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: desenvolvedor backend BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=desenvolvedor%20backend&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: desenvolvedor java BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=desenvolvedor%20java&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: desenvolvedor full stack BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=desenvolvedor%20full%20stack&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: QA / SDET BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=analista%20de%20qualidade%20qa&location=Brazil&f_TPR=r1209600&start=0");
            // Cargos de entrada com nome de "analista" (ex.: "Analista de Sistemas Jr - Gen AI") e
            // vagas júnior de IA generativa — não apareciam nas buscas por desenvolvedor/engenheiro.
            ensureSource(sourceRepository, linkedin, "LinkedIn: analista de sistemas junior BR (14 dias)", SourceType.LINKEDIN,
                    linkedInSearch("(\"analista de sistemas\" OR \"analista desenvolvedor\" OR \"analista de desenvolvimento\") AND (junior OR jr)"));
            ensureSource(sourceRepository, linkedin, "LinkedIn: IA generativa junior BR (14 dias)", SourceType.LINKEDIN,
                    linkedInSearch("(\"gen ai\" OR genai OR \"ia generativa\" OR \"inteligência artificial\" OR \"AI engineer\" OR LLM) AND (junior OR jr OR trainee)"));

            // ── Objetivo de carreira (DevSecOps): DevOps/SRE/Cloud e segurança ──
            // Os cargos-alvo do perfil incluem DevSecOps, DevOps, SRE, Platform, Cloud e AppSec, mas só existia
            // "Gupy: devops": essas vagas só chegavam quando caíam por acaso nas buscas de desenvolvedor.
            // No LinkedIn são só DUAS buscas combinadas, para não aumentar o volume de requisições (429).
            ensureSource(sourceRepository, linkedin, "LinkedIn: DevOps/SRE/Cloud junior BR (14 dias)", SourceType.LINKEDIN,
                    linkedInSearch("(devops OR sre OR \"site reliability\" OR \"platform engineer\" OR cloud OR infraestrutura) AND (junior OR jr OR trainee)"));
            ensureSource(sourceRepository, linkedin, "LinkedIn: segurança/AppSec junior BR (14 dias)", SourceType.LINKEDIN,
                    linkedInSearch("(devsecops OR appsec OR \"application security\" OR \"segurança da informação\" OR cybersecurity OR cibersegurança OR \"security engineer\") AND (junior OR jr OR trainee)"));
            ensureSource(sourceRepository, gupy, "Gupy: sre", SourceType.GUPY,
                    "https://portal.gupy.io/job-search/term=sre");
            ensureSource(sourceRepository, gupy, "Gupy: cloud", SourceType.GUPY,
                    "https://portal.gupy.io/job-search/term=cloud");
            ensureSource(sourceRepository, gupy, "Gupy: devsecops", SourceType.GUPY,
                    "https://portal.gupy.io/job-search/term=devsecops");
            ensureSource(sourceRepository, gupy, "Gupy: segurança da informação", SourceType.GUPY,
                    "https://portal.gupy.io/job-search/term=seguran%C3%A7a%20da%20informa%C3%A7%C3%A3o");
            ensureSource(sourceRepository, gupy, "Gupy: analista de infraestrutura", SourceType.GUPY,
                    "https://portal.gupy.io/job-search/term=analista%20de%20infraestrutura");
            ensureSource(sourceRepository, vagas, "Vagas.com: devops", SourceType.VAGAS_COM,
                    "https://www.vagas.com.br/vagas-de-devops");
            ensureSource(sourceRepository, vagas, "Vagas.com: segurança da informação", SourceType.VAGAS_COM,
                    "https://www.vagas.com.br/vagas-de-seguranca-da-informacao");

            // ── Busca AMPLA por trainee (não-tech é filtrado pelo score) ─────
            ensureSource(sourceRepository, gupy, "Gupy: trainee (ampla)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: trainee BR (14 dias, ampla)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=trainee&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, vagas, "Vagas.com: trainee (ampla)", SourceType.VAGAS_COM,
                    "https://www.vagas.com.br/vagas-de-trainee");
            ensureSourceWithConfig(sourceRepository, infojobs, "InfoJobs: trainee (ampla)", SourceType.HTML,
                    "https://www.infojobs.com.br/empregos.aspx?palabra=trainee", "/vaga-de-|pages=3|pageParam=Page");

            // ── Bancos alvo: empresas prioritárias com buscas dedicadas ──────
            Company itau = ensureCompany(companyRepository, "Itaú Unibanco", "itau-unibanco", "BANK", 1,
                    "https://carreiras.itau.com.br/");
            // Itaú publica no itaupessoas.gupy.io — buscamos pelo nome da empresa via aggregator
            ensureSource(sourceRepository, itau, "Gupy: Itaú Unibanco (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Ita%C3%BA%20Unibanco&limit=100&offset=0");
            ensureSource(sourceRepository, itau, "Gupy: Itaú (busca no título)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=itau&limit=100&offset=0");
            ensureSource(sourceRepository, itau, "Gupy: Itaú Unibanco (busca no título)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=itau%20unibanco&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Itaú trainee BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=itau%20trainee&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Itaú tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=itau%20tecnologia%20junior&location=Brazil&f_TPR=r1209600&start=0");

            Company bradesco = ensureCompany(companyRepository, "Bradesco", "bradesco", "BANK", 1,
                    "https://banco.bradesco/html/classic/sobre/trabalhe-conosco/");
            ensureSource(sourceRepository, bradesco, "Gupy: Bradesco (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Bradesco&limit=100&offset=0");
            ensureSource(sourceRepository, bradesco, "Gupy: bradesco (busca no título)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=bradesco&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Bradesco tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=bradesco%20tecnologia%20junior&location=Brazil&f_TPR=r1209600&start=0");

            Company btg = ensureCompany(companyRepository, "BTG Pactual", "btg-pactual", "BANK", 1,
                    "https://carreiras.btgpactual.com/");
            // BTG não publica na Gupy (a busca por empresa vinha vazia): quadro completo no Greenhouse
            ensureSource(sourceRepository, btg, "BTG Pactual Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/btgpactual/jobs?content=true");
            ensureSource(sourceRepository, linkedin, "LinkedIn: BTG tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=btg%20pactual%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company c6 = ensureCompany(companyRepository, "C6 Bank", "c6-bank", "BANK", 1,
                    "https://carreiras.c6bank.com.br/");
            ensureSource(sourceRepository, c6, "C6 Bank Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/c6bank/jobs?content=true");
            ensureSource(sourceRepository, linkedin, "LinkedIn: C6 Bank junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=c6%20bank%20junior&location=Brazil&f_TPR=r1209600&start=0");

            Company inter = ensureCompany(companyRepository, "Banco Inter", "banco-inter", "BANK", 1,
                    "https://carreiras.bancointer.com.br/");
            // O quadro fica na empresa "Inter" (slug "inter"), a mesma dos anúncios do LinkedIn: ligado a
            // "Banco Inter" as vagas apareceriam duas vezes, uma em cada empresa
            Company interBoard = ensurePriorityCompany(companyRepository, "Inter", "inter", "BANK", "https://carreiras.inter.co/");
            ensureSource(sourceRepository, interBoard, "Inter Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/inter/jobs?content=true");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Banco Inter tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=banco%20inter%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            // ── Buscas de trainee em bancos alvo ─────────────────────────────
            ensureSource(sourceRepository, gupy, "Gupy: trainee banco", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20banco&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee itau", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20itau&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee bradesco", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20bradesco&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee btg", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20btg&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee santander", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20santander&limit=100&offset=0");

            // ── Top 10 bancos do Brasil: cobertura completa ──────────────────
            // (Itaú, Bradesco, BTG, C6 e Inter já estão acima; Santander tem Workday)

            Company bancoDoBrasil = ensureCompany(companyRepository, "Banco do Brasil", "banco-do-brasil", "BANK", 1,
                    "https://www.bb.com.br/site/carreiras/");
            ensureSource(sourceRepository, bancoDoBrasil, "Gupy: Banco do Brasil (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Banco%20do%20Brasil&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Banco do Brasil tecnologia BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=banco%20do%20brasil%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company caixa = ensureCompany(companyRepository, "Caixa Econômica Federal", "caixa-economica-federal", "BANK", 1,
                    "https://www.caixa.gov.br/sobre-a-caixa/trabalhe-na-caixa/");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Caixa tecnologia BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=caixa%20economica%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company safra = ensureCompany(companyRepository, "Banco Safra", "banco-safra", "BANK", 1,
                    "https://www.safra.com.br/sobre/carreiras.htm");
            ensureSource(sourceRepository, safra, "Gupy: Banco Safra (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Safra&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Safra tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=banco%20safra%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company sicredi = ensureCompany(companyRepository, "Sicredi", "sicredi", "BANK", 1,
                    "https://vagas.sicredi.com.br/");
            ensureSource(sourceRepository, sicredi, "Gupy: Sicredi (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Sicredi&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Sicredi tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=sicredi%20tecnologia%20junior&location=Brazil&f_TPR=r1209600&start=0");

            Company sicoob = ensureCompany(companyRepository, "Sicoob", "sicoob", "BANK", 1,
                    "https://www.sicoob.com.br/web/trabalheconosco");
            ensureSource(sourceRepository, sicoob, "Gupy: Sicoob (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=Sicoob&limit=100&offset=0");

            Company citi = ensureCompany(companyRepository, "Citibank Brasil", "citibank-brasil", "BANK", 1,
                    "https://jobs.citi.com/");
            ensureSourceWithConfig(sourceRepository, citi, "Citi Workday: brazil technology", SourceType.WORKDAY,
                    "https://citi.wd5.myworkdayjobs.com/wday/cxs/citi/2/jobs", "brazil technology");
            ensureSource(sourceRepository, linkedin, "LinkedIn: Citi tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=citi%20technology%20analyst&location=Brazil&f_TPR=r1209600&start=0");

            // Digitais/fintechs grandes que faltavam
            Company xp = ensureCompany(companyRepository, "XP Inc.", "xp-inc", "FINTECH", 1,
                    "https://www.xpinc.com/carreiras/");
            // Mesmo motivo do Inter: os anúncios do LinkedIn ("XP Inc.") caem na empresa "XP" (slug "xp")
            Company xpBoard = ensurePriorityCompany(companyRepository, "XP", "xp", "FINTECH", "https://www.xpinc.com/carreiras/");
            ensureSource(sourceRepository, xpBoard, "XP Inc Greenhouse", SourceType.GREENHOUSE,
                    "https://boards-api.greenhouse.io/v1/boards/xpinc/jobs?content=true");
            ensureSource(sourceRepository, linkedin, "LinkedIn: XP tecnologia junior BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=xp%20inc%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company picpay = ensureCompany(companyRepository, "PicPay", "picpay", "FINTECH", 1,
                    "https://picpay.com/carreiras");
            // PicPay não publica na Gupy; o site de carreiras usa Oracle Cloud (sem coletor): fica com o LinkedIn
            ensureSource(sourceRepository, linkedin, "LinkedIn: PicPay tecnologia BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=picpay%20tecnologia&location=Brazil&f_TPR=r1209600&start=0");

            Company pagbank = ensureCompany(companyRepository, "PagBank (PagSeguro)", "pagbank", "FINTECH", 1,
                    "https://pagseguro.gupy.io/");
            ensureSource(sourceRepository, pagbank, "Gupy: PagBank (empresa)", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?term=PagBank&limit=100&offset=0");

            // Nubank: o quadro do Greenhouse ficou vazio (fonte aposentada); a cobertura vem do LinkedIn
            ensureSource(sourceRepository, linkedin, "LinkedIn: Nubank BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=nubank&location=Brazil&f_TPR=r1209600&start=0");

            // Top tech brasileiras sem quadro público em ATS (Greenhouse/Ashby/Lever conferidos em 02/12/2026):
            // UMA busca combinada no LinkedIn, para não aumentar o volume de requisições (429). Nomes genéricos
            // (Enter, Decade, Alice) ficam de fora da busca; as vagas deles chegam pelas buscas por cargo.
            ensureSource(sourceRepository, linkedin, "LinkedIn: top tech brasileiras (14 dias)", SourceType.LINKEDIN,
                    linkedInSearch("(Tractian OR Neospace OR Rivio OR A5X OR Mombak OR iFood OR InfinitePay)"));

            // Buscas trainee para os bancões restantes
            ensureSource(sourceRepository, gupy, "Gupy: trainee nubank", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20nubank&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee xp", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20xp&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee banco do brasil", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20banco%20do%20brasil&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee safra", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20safra&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee sicredi", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20sicredi&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee c6", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20c6&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee inter", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20inter&limit=100&offset=0");
            ensureSource(sourceRepository, gupy, "Gupy: trainee picpay", SourceType.GUPY,
                    "https://employability-portal.gupy.io/api/v1/jobs?jobName=trainee%20picpay&limit=100&offset=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: trainee banco BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=trainee%20banco&location=Brazil&f_TPR=r1209600&start=0");
            ensureSource(sourceRepository, linkedin, "LinkedIn: programa trainee fintech BR (14 dias)", SourceType.LINKEDIN,
                    "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=programa%20trainee%20fintech&location=Brazil&f_TPR=r1209600&start=0");

            // Eleva prioridade de empresas-alvo já existentes
            companyRepository.findBySlug("nubank").ifPresent(c -> {
                if (c.getPriority() != 1) { c.setPriority(1); companyRepository.save(c); }
            });

            seedPrioritySearch(companyRepository, sourceRepository, santander, nubank, itau, btg);

            retireSources(sourceRepository);
            tuneSources(sourceRepository);

            log.info("Seed concluído: {} empresas e {} fontes.",
                    companyRepository.count(), sourceRepository.count());
        };
    }

    /** Desativa as fontes de {@link #RETIRED_SOURCES} em bancos que já as tinham (o histórico de coletas fica). */
    void retireSources(JobSourceRepository repository) {
        for (JobSource source : repository.findAll()) {
            if (source.isActive() && RETIRED_SOURCES.contains(source.getName())) {
                source.setActive(false);
                repository.save(source);
                log.info("Fonte desativada (deixou de funcionar): {}", source.getName());
            }
        }
    }

    /** Intervalo padrão antigo (15 min) — só ele é ajustado; intervalos alterados à mão são respeitados. */
    private static final int LEGACY_INTERVAL_SECONDS = 900;
    /** LinkedIn: buscas de 14/30 dias não mudam de minuto a minuto; o acesso anônimo tem limite baixo (429). */
    private static final int LINKEDIN_INTERVAL_SECONDS = 3600;
    private static final int LINKEDIN_PRIORITY_INTERVAL_SECONDS = 1800;
    private static final int GUPY_INTERVAL_SECONDS = 1800;

    /**
     * Reduz o volume de requisições (causa dos HTTP 429):
     * <ul>
     *   <li>desativa buscas do LinkedIn REPETIDAS (mesmas palavras-chave; ex.: "(7 dias)" antigas, contidas nas
     *       "(14 dias)") — fica a de janela maior, preferindo a prioritária;</li>
     *   <li>amplia o intervalo do LinkedIn (1 h; prioritárias 30 min) e da Gupy (30 min).</li>
     * </ul>
     */
    void tuneSources(JobSourceRepository repository) {
        java.util.List<JobSource> linkedin = repository.findAll().stream()
                .filter(s -> s.isActive() && s.getSourceType() == SourceType.LINKEDIN)
                .toList();
        java.util.Map<String, java.util.List<JobSource>> byKeywords = new java.util.HashMap<>();
        for (JobSource s : linkedin) {
            String keywords = queryParam(s.getEndpointUrl(), "keywords");
            if (keywords != null) {
                byKeywords.computeIfAbsent(keywords.toLowerCase(java.util.Locale.ROOT).trim(), k -> new java.util.ArrayList<>()).add(s);
            }
        }
        int deactivated = 0;
        for (java.util.List<JobSource> group : byKeywords.values()) {
            if (group.size() < 2) continue;
            JobSource keep = group.stream()
                    .max(java.util.Comparator.comparingLong((JobSource s) -> windowSeconds(s.getEndpointUrl()))
                            .thenComparing(JobSource::isPriority)
                            .thenComparing(JobSource::getName, java.util.Comparator.reverseOrder()))
                    .orElseThrow();
            for (JobSource s : group) {
                if (s != keep) {
                    s.setActive(false);
                    repository.save(s);
                    deactivated++;
                    log.info("Fonte repetida desativada: '{}' (coberta por '{}')", s.getName(), keep.getName());
                }
            }
        }

        int retuned = 0;
        for (JobSource s : repository.findAll()) {
            if (!s.isActive() || s.getPollingIntervalSeconds() != LEGACY_INTERVAL_SECONDS) continue;
            int target = switch (s.getSourceType()) {
                case LINKEDIN -> s.isPriority() ? LINKEDIN_PRIORITY_INTERVAL_SECONDS : LINKEDIN_INTERVAL_SECONDS;
                case GUPY -> GUPY_INTERVAL_SECONDS;
                default -> LEGACY_INTERVAL_SECONDS;
            };
            if (target != LEGACY_INTERVAL_SECONDS) {
                s.setPollingIntervalSeconds(target);
                repository.save(s);
                retuned++;
            }
        }
        if (deactivated > 0 || retuned > 0) {
            log.info("Volume de coleta ajustado: {} fonte(s) repetida(s) desativada(s), {} com intervalo ampliado.",
                    deactivated, retuned);
        }
    }

    /** Janela de publicação da busca do LinkedIn (f_TPR=r{segundos}); 0 se ausente. */
    static long windowSeconds(String url) {
        String tpr = queryParam(url, "f_TPR");
        if (tpr == null || !tpr.matches("r\\d+")) return 0;
        return Long.parseLong(tpr.substring(1));
    }

    private static String queryParam(String url, String name) {
        int q = url == null ? -1 : url.indexOf('?');
        if (q < 0) return null;
        for (String pair : url.substring(q + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /** Termos de cargos de entrada usados nas buscas prioritárias do LinkedIn. */
    private static final String ENTRY_LEVEL_QUERY =
            "(trainee OR graduate OR \"early career\" OR \"new grad\" OR junior OR \"engineer I\" OR SDE)";

    /** Fontes já existentes que também entram na busca prioritária. */
    private static final java.util.Set<String> EXISTING_PRIORITY_SOURCES = java.util.Set.of(
            "Nubank Ashby",
            "Santander Workday: tecnologia",
            "Santander Workday: desenvolvedor",
            "Gupy: trainee itau",
            "Gupy: trainee btg",
            "Gupy: trainee santander",
            "Gupy: trainee nubank",
            "LinkedIn: Itaú trainee BR (14 dias)",
            "LinkedIn: Nubank BR (14 dias)",
            "LinkedIn: software engineer I BR (14 dias)",
            "LinkedIn: SDE BR (14 dias)");

    /**
     * Busca prioritária (URGÊNCIA): Santander/F1RST, Mercado Livre, Mastercard, Visa, Nubank,
     * Itaú, BTG, Google, Microsoft e Amazon × Trainee, Graduate Program, Early Career, New Grad,
     * SDE I, Software Engineer I e Analyst/Engineer Junior. Essas fontes são coletadas antes
     * de todas as outras no startup (ver CollectionScheduler).
     */
    private void seedPrioritySearch(CompanyRepository companyRepository, JobSourceRepository sourceRepository,
                                    Company santander, Company nubank, Company itau, Company btg) {
        Company mercadoLivre = ensurePriorityCompany(companyRepository, "Mercado Livre", "mercado-livre", "TECH",
                "https://careers-meli.mercadolibre.com/");
        Company mastercard = ensurePriorityCompany(companyRepository, "Mastercard", "mastercard", "FINTECH",
                "https://careers.mastercard.com/");
        Company visa = ensurePriorityCompany(companyRepository, "Visa", "visa", "FINTECH",
                "https://corporate.visa.com/en/jobs/");
        Company google = ensurePriorityCompany(companyRepository, "Google", "google", "TECH",
                "https://www.google.com/about/careers/applications/");
        Company microsoft = ensurePriorityCompany(companyRepository, "Microsoft", "microsoft", "TECH",
                "https://jobs.careers.microsoft.com/");
        Company amazon = ensurePriorityCompany(companyRepository, "Amazon", "amazon", "TECH",
                "https://www.amazon.jobs/");

        ensurePriorityLinkedIn(sourceRepository, santander, "Santander/F1RST", "(Santander OR F1RST)");
        ensurePriorityLinkedIn(sourceRepository, mercadoLivre, "Mercado Livre", "(\"Mercado Livre\" OR \"Mercado Pago\")");
        ensurePriorityLinkedIn(sourceRepository, mastercard, "Mastercard", "Mastercard");
        ensurePriorityLinkedIn(sourceRepository, visa, "Visa", "Visa");
        ensurePriorityLinkedIn(sourceRepository, nubank, "Nubank", "Nubank");
        ensurePriorityLinkedIn(sourceRepository, itau, "Itaú", "(Itaú OR Itau)");
        ensurePriorityLinkedIn(sourceRepository, btg, "BTG Pactual", "BTG");
        ensurePriorityLinkedIn(sourceRepository, google, "Google", "Google");
        ensurePriorityLinkedIn(sourceRepository, microsoft, "Microsoft", "Microsoft");
        ensurePriorityLinkedIn(sourceRepository, amazon, "Amazon/AWS", "(Amazon OR AWS)");

        markPriority(sourceRepository, ensureSourceWithConfig(sourceRepository, mastercard,
                "Prioritária Workday: Mastercard brazil", SourceType.WORKDAY,
                "https://mastercard.wd1.myworkdayjobs.com/wday/cxs/mastercard/CorporateCareers/jobs", "brazil"));

        sourceRepository.findAll().stream()
                .filter(s -> EXISTING_PRIORITY_SOURCES.contains(s.getName()))
                .forEach(s -> markPriority(sourceRepository, s));
    }

    private Company ensurePriorityCompany(CompanyRepository repository, String name, String slug,
                                          String category, String careersUrl) {
        Company company = ensureCompany(repository, name, slug, category, 1, careersUrl);
        if (company.getPriority() != 1) {
            company.setPriority(1);
            repository.save(company);
        }
        return company;
    }

    /** URL de busca LinkedIn (guest, Brasil, últimos 14 dias) para as palavras-chave informadas. */
    private static String linkedInSearch(String keywords) {
        return "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords="
                + java.net.URLEncoder.encode(keywords, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20")
                + "&location=Brazil&f_TPR=r1209600&start=0";
    }

    /** Busca LinkedIn (Brasil, últimos 30 dias) por empresa-alvo AND cargos de entrada. */
    private void ensurePriorityLinkedIn(JobSourceRepository repository, Company company,
                                        String label, String companyQuery) {
        String keywords = companyQuery + " AND " + ENTRY_LEVEL_QUERY;
        String url = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords="
                + java.net.URLEncoder.encode(keywords, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20")
                + "&location=Brazil&f_TPR=r2592000&start=0";
        markPriority(repository, ensureSourceWithConfig(repository, company,
                "Prioritária LinkedIn: " + label + " (30 dias)", SourceType.LINKEDIN, url, "pages=5"));
    }

    private void markPriority(JobSourceRepository repository, JobSource source) {
        if (!source.isPriority()) {
            source.setPriority(true);
            repository.save(source);
        }
    }

    private Company ensureCompany(CompanyRepository repository, String name, String slug,
                                  String category, int priority, String careersUrl) {
        return repository.findBySlug(slug)
                .orElseGet(() -> {
                    Company created = new Company(name, slug, category, priority, careersUrl);
                    // Empresa do catálogo (company-classification.csv): a classificação do catálogo prevalece
                    classifier.apply(created);
                    return repository.save(created);
                });
    }

    private void ensureSource(JobSourceRepository repository, Company company, String name,
                              SourceType type, String endpointUrl) {
        ensureSourceWithConfig(repository, company, name, type, endpointUrl, null);
    }

    private JobSource ensureSourceWithConfig(JobSourceRepository repository, Company company, String name,
                                             SourceType type, String endpointUrl, String configuration) {
        var existing = repository.findByCompanyId(company.getId()).stream()
                .filter(s -> s.getName().equals(name))
                .findFirst();
        if (existing.isEmpty()) {
            JobSource source = new JobSource(company.getId(), name, type, endpointUrl, 900);
            source.setConfiguration(configuration);
            repository.save(source);
            log.info("Fonte criada: {}", name);
            return source;
        }
        // Atualiza fontes já existentes quando o endpoint OU a configuração mudam
        // (ex.: nova janela f_TPR, novo filtro de links) e reagenda a execução.
        JobSource source = existing.get();
        boolean endpointChanged = !java.util.Objects.equals(source.getEndpointUrl(), endpointUrl);
        boolean configChanged = !java.util.Objects.equals(source.getConfiguration(), configuration);
        if (endpointChanged || configChanged) {
            source.setEndpointUrl(endpointUrl);
            source.setConfiguration(configuration);
            source.setNextRunAt(java.time.Instant.now());
            repository.save(source);
            log.info("Fonte atualizada ({}): {}",
                    endpointChanged ? "novo endpoint" : "nova configuração", name);
        }
        return source;
    }
}

