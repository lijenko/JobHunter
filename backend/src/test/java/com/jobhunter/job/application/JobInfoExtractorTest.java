package com.jobhunter.job.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobInfoExtractorTest {

    private final JobInfoExtractor extractor = new JobInfoExtractor();

    @Test
    void shouldExtractSalaryWithContext() {
        var info = extractor.extract("Trainee 2026",
                "Salário: R$ 3.500,00 + benefícios. Contrato CLT.");
        assertEquals("R$ 3.500,00", info.salary());
    }

    @Test
    void shouldExtractSalaryRange() {
        var info = extractor.extract("Dev Júnior",
                "Remuneração de R$ 3.000,00 a R$ 4.500,00 conforme experiência.");
        assertEquals("R$ 3.000,00 a R$ 4.500,00", info.salary());
    }

    @Test
    void shouldExtractBolsaForTrainee() {
        var info = extractor.extract("Programa Trainee",
                "Bolsa-auxílio de R$ 2.800,00 durante o programa.");
        assertEquals("R$ 2.800,00", info.salary());
    }

    @Test
    void shouldExtractContractDuration() {
        var info = extractor.extract("Trainee TI",
                "Programa de 24 meses com possibilidade de efetivação. Regime CLT.");
        assertTrue(info.contract().contains("24 meses"), "Contrato: " + info.contract());
    }

    @Test
    void shouldExtractBenefits() {
        var info = extractor.extract("Dev Júnior",
                "Oferecemos vale refeição, plano de saúde, Gympass e day off no aniversário.");
        assertTrue(info.benefits().contains("Vale Refeição"));
        assertTrue(info.benefits().contains("Plano de Saúde"));
        assertTrue(info.benefits().contains("Gympass/Wellhub"));
        assertTrue(info.benefits().contains("Day Off"));
    }

    @Test
    void shouldReturnNullsWhenNothingFound() {
        var info = extractor.extract("Dev", "Vaga para desenvolvedor.");
        assertNull(info.salary());
        assertNull(info.contract());
        assertNull(info.benefits());
    }

    @Test
    void shouldHandleNullInput() {
        var info = extractor.extract(null, null);
        assertNull(info.salary());
    }
}

