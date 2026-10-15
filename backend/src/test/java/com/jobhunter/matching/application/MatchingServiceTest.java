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
    void scoreShouldNeverExceedBounds() {
        Company company = new Company("Nubank", "nubank", "FINTECH", 1, null);
        Job job = job("Software Engineer Backend Júnior",
                "Java Spring Boot AWS Docker PostgreSQL Kubernetes", Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, company);

        assertTrue(result.score() <= 100 && result.score() >= 0);
    }
}

