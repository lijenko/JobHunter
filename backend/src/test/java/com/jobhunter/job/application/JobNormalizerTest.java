package com.jobhunter.job.application;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JobNormalizerTest {

    private final JobNormalizer normalizer = new JobNormalizer();

    @Test
    void shouldNormalizeSoftwareEngineerTitles() {
        assertEquals("Software Engineer", normalizer.normalizeTitle("Engenheiro de Software Júnior"));
        assertEquals("Software Engineer", normalizer.normalizeTitle("Software Engineer I"));
        assertEquals("Software Engineer", normalizer.normalizeTitle("Pessoa Desenvolvedora"));
    }

    @Test
    void shouldNormalizeGenderNeutralAndAbbreviatedTitles() {
        // Vaga real que não era reconhecida: "Engenheiro(a) de Software I" (Alura)
        assertEquals("Software Engineer", normalizer.normalizeTitle("Engenheiro(a) de Software I"));
        assertEquals("Software Engineer", normalizer.normalizeTitle("Desenvolvedor(a) Java"));
        assertEquals("Software Engineer", normalizer.normalizeTitle("SDE-I"));
        assertEquals("Software Engineer", normalizer.normalizeTitle("Software Development Engineer"));
    }

    @Test
    void shouldDetectJuniorFromNumericLevelInNeutralTitle() {
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("Engenheiro(a) de Software I", null));
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("SDE-I", null));
    }

    @Test
    void shouldNormalizeBackendTitle() {
        assertEquals("Backend Developer", normalizer.normalizeTitle("Pessoa Desenvolvedora Backend Jr"));
        assertEquals("Backend Developer", normalizer.normalizeTitle("Desenvolvedor(a) Back-end"));
    }

    @Test
    void shouldDetectJuniorFromTitle() {
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("Desenvolvedor Júnior", null));
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("Backend Developer Jr", null));
    }

    @Test
    void shouldDetectSeniorFromTitle() {
        assertEquals(Seniority.SENIOR, normalizer.detectSeniority("Senior Software Engineer", null));
        assertEquals(Seniority.SENIOR, normalizer.detectSeniority("Engenheiro de Software Sênior", null));
    }

    @Test
    void shouldDetectTraineeAndIntern() {
        assertEquals(Seniority.TRAINEE, normalizer.detectSeniority("Programa Trainee 2026", null));
        assertEquals(Seniority.INTERN, normalizer.detectSeniority("Estágio em Desenvolvimento", null));
    }

    @Test
    void jovemAprendizETratadoComoEstagio() {
        assertEquals(Seniority.INTERN, normalizer.detectSeniority("Jovem Aprendiz - Segurança Da Informação",
                "Programa para jovens. Trilha trainee de tecnologia."));
        assertEquals(Seniority.INTERN, normalizer.detectSeniority("Programa Aprendiz - Vagas para todo o Brasil", null));
        assertEquals(Seniority.INTERN, normalizer.detectSeniority("Assistente de TI", "Vaga de Jovem Aprendiz."));
        // "aprendizagem" na descrição não é contrato de aprendiz
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("Desenvolvedor Júnior",
                "Cultura de aprendizagem contínua."));
        assertEquals(Seniority.UNKNOWN, normalizer.detectSeniority("Desenvolvedor",
                "Ambiente de aprendizagem e crescimento."));
    }

    @Test
    void shouldDetectSeniorFromYearsOfExperience() {
        assertEquals(Seniority.SENIOR,
                normalizer.detectSeniority("Software Engineer", "Requisitos: 7+ years of experience"));
    }

    @Test
    void shouldDetectRomanNumeralLevels() {
        // Bug reportado: nível III é senior, não júnior
        assertEquals(Seniority.SENIOR,
                normalizer.detectSeniority("Pessoa Desenvolvedora Backend Java/Kotlin III (Tech Operações)", null));
        assertEquals(Seniority.SENIOR, normalizer.detectSeniority("Software Engineer IV", null));
        assertEquals(Seniority.MID, normalizer.detectSeniority("Software Engineer II", null));
        assertEquals(Seniority.JUNIOR, normalizer.detectSeniority("Software Engineer I", null));
    }

    @Test
    void shouldDetectRemoteWorkMode() {
        assertEquals(WorkMode.REMOTE, normalizer.detectWorkMode("Remote - Brazil", null));
        assertEquals(WorkMode.REMOTE, normalizer.detectWorkMode("São Paulo", "Trabalho remoto disponível"));
    }

    @Test
    void shouldDetectHybridWorkMode() {
        assertEquals(WorkMode.HYBRID, normalizer.detectWorkMode("São Paulo (Híbrido)", null));
    }

    @Test
    void shouldNormalizeLocation() {
        assertEquals("sao-paulo", normalizer.normalizeLocation("São Paulo"));
    }

    @Test
    void dedupKeyShouldMatchSameJobAcrossSources() {
        // Workday: "IT Developer I- Full Stack " | LinkedIn: "IT Developer I - Full Stack"
        assertEquals(normalizer.dedupKey("IT Developer I- Full Stack "),
                normalizer.dedupKey("IT Developer I - Full Stack"));
    }

    @Test
    void dedupKeyShouldKeepDifferentLevelsDistinct() {
        assertEquals(false, normalizer.dedupKey("IT Developer I - Full Stack")
                .equals(normalizer.dedupKey("IT Developer II - Full Stack")));
    }
}

