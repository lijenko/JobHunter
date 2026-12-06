package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Garante que o perfil real (application.yml) pontua bem vagas de entrada que interessam. */
class ApplicationProfileScoringTest {

    private static final String GEN_AI_DESCRIPTION = """
            Como um(a) Analista de Sistemas Jr - Gen AI, você será responsável por desenvolver PoCs e MVPs
            com IA Generativa (GPT/OpenAI, Claude/Anthropic e Gemini/Google), RAG e AI Agents.
            Requisitos: experiência em Engenharia de Software e desenvolvimento de aplicações
            (Python, Java ou JavaScript/TypeScript). Diferenciais: cloud (AWS, Azure ou GCP), containers e Docker.
            Local de trabalho: Av. Dr Chucri Zaidan, São Paulo.
            """;

    private final JobNormalizer normalizer = new JobNormalizer();

    private MatchingService serviceFromApplicationYml() throws IOException {
        var environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
                .forEach(environment.getPropertySources()::addLast);
        MatchProfileProperties profile = new Binder(ConfigurationPropertySources.get(environment))
                .bind("job-hunter.profile", MatchProfileProperties.class)
                .orElseThrow(() -> new IllegalStateException("job-hunter.profile ausente"));
        return new MatchingService(profile);
    }

    private Job job(String title, String description) {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(), "li-1", title, "https://example.com", "h", "c");
        job.setDescription(description);
        job.setLocation("São Paulo, São Paulo, Brasil");
        job.setNormalizedTitle(normalizer.normalizeTitle(title));
        job.setSeniority(normalizer.detectSeniority(title, description));
        job.setWorkMode(normalizer.detectWorkMode(job.getLocation(), description));
        job.setPublishedAt(Instant.now().minus(Duration.ofDays(3)));
        return job;
    }

    @Test
    void analistaDeSistemasJrGenAiPassaDoScoreMinimo() throws IOException {
        Company samsung = new Company("Samsung SDS Latin America", "samsung-sds", "DISCOVERED", 3, null);

        int score = serviceFromApplicationYml()
                .score(job("Analista de Sistemas Jr - Gen AI", GEN_AI_DESCRIPTION), samsung).score();

        assertThat(score).isGreaterThanOrEqualTo(60);
    }
}
