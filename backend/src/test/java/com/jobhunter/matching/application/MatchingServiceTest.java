package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchingServiceTest {

    private final MatchProfileProperties profile = new MatchProfileProperties(
            List.of("Java", "Spring Boot", "AWS", "Docker", "PostgreSQL"),
            List.of("Software Engineer", "Backend"),
            List.of("São Paulo", "Brasil", "Remote"),
            List.of("Senior", "Staff", "Principal", "Lead", "Manager"),
            List.of("Gerente", "Vendedor", "Farmacêutico", "Operacional", "Administrativo", "Comercial")
    );

    private final MatchingService service = new MatchingService(profile);

    private Job job(String title, String description, Seniority seniority, WorkMode workMode) {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(), "ext-1", title,
                "https://example.com/apply", "hash-i", "hash-c");
        job.setDescription(description);
        job.setSeniority(seniority);
        job.setWorkMode(workMode);
        return job;
    }

    @Test
    void juniorJobWithMatchingTechShouldScoreHigh() {
        Company company = new Company("Nubank", "nubank", "FINTECH", 1, null);
        Job job = job("Software Engineer I", "Java, Spring Boot, AWS, Docker e PostgreSQL",
                Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, company);

        assertTrue(result.score() >= 75, "Score deveria ser alto, foi " + result.score());
    }

    @Test
    void vagaAfirmativaMantemScoreEInformaOGrupo() {
        Company company = new Company("Nubank", "nubank", "FINTECH", 1, null);
        Job pcd = job("Software Engineer I - Exclusiva para PCD", "Java, Spring Boot, AWS, Docker e PostgreSQL",
                Seniority.JUNIOR, WorkMode.REMOTE);
        Job negras = job("Software Engineer I - Vaga afirmativa para pessoas negras",
                "Java, Spring Boot, AWS, Docker e PostgreSQL", Seniority.JUNIOR, WorkMode.REMOTE);

        // Visibilidade fica com as configurações do usuário; o score mede só a compatibilidade
        MatchingService.MatchResult result = service.score(pcd, company);
        assertTrue(result.score() >= 75);
        assertTrue(result.risks().stream().anyMatch(r -> r.contains("Pessoas com deficiência")));
        assertTrue(service.score(negras, company).score() >= 75);
    }

    @Test
    void seniorJobShouldBePenalized() {
        Job job = job("Senior Software Engineer", "Java e AWS", Seniority.SENIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() < 40, "Vaga senior deveria ter score baixo, foi " + result.score());
    }

    @Test
    void staffJobShouldScoreZero() {
        Job job = job("Staff Engineer", null, Seniority.STAFF, WorkMode.UNKNOWN);

        MatchingService.MatchResult result = service.score(job, null);

        assertEquals(0, result.score());
    }

    @Test
    void internshipShouldBePenalized() {
        Job job = job("Estágio em Desenvolvimento Java", "Java e Spring Boot", Seniority.INTERN, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() < 40, "Estágio deveria ter score baixo, foi " + result.score());
    }

    @Test
    void nonTechTraineeShouldBePenalized() {
        Job job = job("Trainee Comercial - Vendas", "Atuar com carteira de clientes e metas de vendas.",
                Seniority.TRAINEE, WorkMode.ONSITE);

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() < 30, "Trainee não-tech deveria ter score baixo, foi " + result.score());
    }

    @Test
    void techTraineeShouldScoreHighEvenWithGenericTitle() {
        Job job = job("Trainee Accenture Masters",
                "Programa de trainee com atuação em tecnologia, desenvolvimento de software, cloud e dados. Java, Python e SQL.",
                Seniority.TRAINEE, WorkMode.HYBRID);
        job.setLocation("São Paulo, SP");

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() >= 60, "Trainee tech deveria ter score alto, foi " + result.score());
    }

    @Test
    void structuredTraineeProgramShouldReachNotificationThreshold() {
        // Vaga real não notificada: "Trainee Ambev 2026" (oTrainee) — sem descrição
        // técnica, mas é um programa de trainee estruturado com salário divulgado.
        Job job = job("Remuneração de R$ 9.500 – Trainee Ambev 2026 abre inscrições!",
                "Programa de trainee com duração de 24 meses. Modelo presencial.",
                Seniority.TRAINEE, WorkMode.ONSITE);
        job.setLocation("Brasil");
        job.setSalaryInfo("R$ 9.500");

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() >= 60,
                "Programa de trainee deveria atingir o mínimo de notificação, foi " + result.score());
    }

    @Test
    void nonTechTraineeProgramShouldStillBePenalized() {
        Job job = job("Programa de Trainee Comercial 2026", "Metas de vendas e carteira de clientes.",
                Seniority.TRAINEE, WorkMode.ONSITE);
        job.setLocation("Brasil");

        MatchingService.MatchResult result = service.score(job, null);

        assertTrue(result.score() < 30, "Trainee não-tech deveria seguir com score baixo, foi " + result.score());
    }

    @Test
    void tituloNaoTechVenceMesmoComSoftwareNaDescricao() {
        // Caso real: "Engenheiro Civil de Obras Trainee" (Cyrela) aparecia com 68 por citar software/Excel
        MatchingService civil = new MatchingService(new MatchProfileProperties(
                List.of("Java", "AWS"), List.of("Software Engineer"), List.of("São Paulo"), List.of("Senior"),
                List.of("Civil", "Obras")));
        Job job = job("Engenheiro Civil de Obras Trainee | São Paulo/SP",
                "Acompanhamento de obras, uso de software AutoCAD, Excel avançado e Power BI para relatórios.",
                Seniority.TRAINEE, WorkMode.ONSITE);

        MatchingService.MatchResult result = civil.score(job, null);

        assertEquals("NON_TECH", result.careerTrack());
        assertTrue(result.score() < 40, "Vaga de engenharia civil deveria ter score baixo, foi " + result.score());
    }

    @Test
    void termoNaoTechNaoDerrubaVagaComTituloDeTecnologia() {
        Job job = job("Desenvolvedor Java Júnior - Time Comercial", "Java, Spring Boot e AWS em APIs REST.",
                Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, null);

        assertEquals("BACKEND", result.careerTrack());
        assertTrue(result.penalties().stream().anyMatch(p -> p.startsWith("-15")),
                "Só a penalidade leve (-15), não a de vaga não-tech: " + result.penalties());
    }

    @Test
    void cargoDeSuporteNoTituloEhOperacional() {
        // Caso real: "IT Analyst I (Suporte)" no topo do radar com 79
        Job suporte = job("IT Analyst I (Suporte)",
                "Atuar no suporte aos usuários, instalação de softwares e configuração de notebooks. Conhecimento em Windows e redes.",
                Seniority.JUNIOR, WorkMode.ONSITE);
        Job sre = job("SRE Júnior - Suporte à Produção",
                "Automação com Terraform, pipelines CI/CD, Kubernetes, observabilidade com Prometheus e Grafana.",
                Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult suporteResult = service.score(suporte, null);
        MatchingService.MatchResult sreResult = service.score(sre, null);

        assertEquals("OPERATIONAL", suporteResult.opportunityType());
        assertTrue(suporteResult.score() < 70, "Suporte não deveria ficar no topo, foi " + suporteResult.score());
        assertTrue(sreResult.score() > suporteResult.score());
        assertTrue(!"OPERATIONAL".equals(sreResult.opportunityType()), "SRE de suporte à produção é engenharia");
    }

    @Test
    void requisitosLidosPelaIaPesamNaCompatibilidadeTecnica() {
        Job cobre = job("Desenvolvedor Júnior", "Vaga de desenvolvimento.", Seniority.JUNIOR, WorkMode.REMOTE);
        cobre.applyAiInsight("""
                {"techRole":true,"roleArea":"BACKEND","seniority":"JUNIOR","workType":"ENGINEERING",
                 "requiredSkills":["Java","Spring Boot"],"niceToHaveSkills":["AWS"]}""");
        Job falta = job("Desenvolvedor Júnior", "Vaga de desenvolvimento.", Seniority.JUNIOR, WorkMode.REMOTE);
        falta.applyAiInsight("""
                {"techRole":true,"roleArea":"BACKEND","seniority":"JUNIOR","workType":"ENGINEERING",
                 "requiredSkills":["Java","Kubernetes","Terraform"],"niceToHaveSkills":[]}""");

        MatchingService.MatchResult bom = service.score(cobre, null);
        MatchingService.MatchResult ruim = service.score(falta, null);

        MatchingService.Criterion techBom = bom.criteria().get(0);
        MatchingService.Criterion techRuim = ruim.criteria().get(0);
        assertTrue(techBom.value() > techRuim.value(), techBom.value() + " <= " + techRuim.value());
        assertTrue(techRuim.detail().startsWith("Requisitos obrigatórios (leitura da IA): atende 1 de 3"), techRuim.detail());
        assertTrue(ruim.missingSkills().stream().anyMatch(s -> s.contains("Kubernetes")), ruim.missingSkills().toString());
        assertTrue(bom.score() > ruim.score());
    }

    @Test
    void ajusteDoUsuarioFicaExplicado() {
        Job job = job("Software Engineer I", "Java, Spring Boot, AWS", Seniority.JUNIOR, WorkMode.REMOTE);
        MatchingService.MatchResult base = service.score(job, null);
        MatchingService.MatchResult menos = MatchingService.adjusted(base, -9, List.of("-9 pelo seu feedback: teste"));
        assertEquals(Math.max(0, base.score() - 9), menos.score());
        assertTrue(menos.penalties().contains("-9 pelo seu feedback: teste"));
        assertEquals(base, MatchingService.adjusted(base, 0, List.of()));
    }

    @Test
    void scoreShouldNeverExceedBounds() {
        Company company = new Company("Nubank", "nubank", "FINTECH", 1, null);
        Job job = job("Software Engineer Backend Júnior",
                "Java Spring Boot AWS Docker PostgreSQL Kubernetes", Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, company);

        assertTrue(result.score() <= 100 && result.score() >= 0);
    }
}

