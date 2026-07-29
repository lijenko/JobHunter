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
            List.of("São Paulo", "Remote"),
            List.of("Senior", "Staff", "Principal", "Lead", "Manager")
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
    void scoreShouldNeverExceedBounds() {
        Company company = new Company("Nubank", "nubank", "FINTECH", 1, null);
        Job job = job("Software Engineer Backend Júnior",
                "Java Spring Boot AWS Docker PostgreSQL Kubernetes", Seniority.JUNIOR, WorkMode.REMOTE);

        MatchingService.MatchResult result = service.score(job, company);

        assertTrue(result.score() <= 100 && result.score() >= 0);
    }
}

