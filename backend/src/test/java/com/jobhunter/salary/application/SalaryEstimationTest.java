package com.jobhunter.salary.application;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SalaryEstimationTest {

    private static SalaryEstimation.Sample s(String track, String seniority, String contract, int min, int max) {
        return new SalaryEstimation.Sample("Vaga " + track, "Empresa", track, seniority, contract, "São Paulo, SP",
                min, max, "https://x/" + min, Instant.now());
    }

    @Test
    void mesmaAreaENivelComConfiancaPelaQuantidade() {
        List<SalaryEstimation.Sample> qa = new ArrayList<>();
        for (int v : new int[] {3000, 3200, 3500, 3800, 4000, 4200}) {
            qa.add(s("QA", "JUNIOR", "CLT", v, v));
        }
        SalaryEstimation.Estimate e = SalaryEstimation.estimate("JUNIOR", "QA", null, qa, 3);

        assertThat(e.status()).isEqualTo(SalaryEstimation.Status.ESTIMATED);
        assertThat(e.basis()).startsWith("Júnior · ").doesNotContain("todas as áreas");
        assertThat(e.confidence()).isEqualTo(SalaryEstimation.Confidence.MODERADA);
        assertThat(e.sampleSize()).isEqualTo(6);
        assertThat(e.marketMin()).isLessThanOrEqualTo(e.likelyMin());
        assertThat(e.likelyMax()).isLessThanOrEqualTo(e.marketMax());
        assertThat(e.suggestedAsk() % 100).isZero();
        assertThat(e.suggestedAsk()).isBetween(e.likelyMin(), e.marketMax());
        assertThat(e.sources()).hasSize(6);
    }

    @Test
    void poucasAmostrasDaAreaAbreParaTecnologiaComConfiancaBaixa() {
        List<SalaryEstimation.Sample> samples = List.of(
                s("QA", "JUNIOR", "CLT", 3500, 3500),
                s("SOFTWARE", "JUNIOR", "CLT", 3800, 4200),
                s("BACKEND", "JUNIOR", null, 4500, 5000),
                s("DATA", "JUNIOR", "PJ", 6000, 6000));
        SalaryEstimation.Estimate e = SalaryEstimation.estimate("JUNIOR", "QA", null, samples, 3);

        assertThat(e.status()).isEqualTo(SalaryEstimation.Status.ESTIMATED);
        assertThat(e.basis()).isEqualTo("Júnior · tecnologia (todas as áreas)");
        assertThat(e.confidence()).isEqualTo(SalaryEstimation.Confidence.BAIXA);
        assertThat(e.notes()).anyMatch(n -> n.startsWith("Poucas vagas de"));
        assertThat(e.notes()).anyMatch(n -> n.contains("PJ"));
        assertThat(e.shortLabel()).startsWith("Estimativa R$ ").contains("confiança baixa").contains("4 vagas comparáveis");
    }

    @Test
    void estagioBolsaOutroNivelEValorImplausivelNaoEntram() {
        List<SalaryEstimation.Sample> samples = List.of(
                s("QA", "JUNIOR", "ESTAGIO", 2000, 2000),
                s("QA", "JUNIOR", "BOLSA", 2500, 2500),
                s("QA", "INTERN", null, 1500, 1500),
                s("QA", "MID", "CLT", 8000, 8000),
                s("QA", "JUNIOR", "CLT", 500, 500),
                s("NON_TECH", "JUNIOR", "CLT", 4000, 4000),
                s("QA", "JUNIOR", "CLT", 3500, 3500));
        SalaryEstimation.Estimate e = SalaryEstimation.estimate("JUNIOR", "QA", null, samples, 3);

        assertThat(e.status()).isEqualTo(SalaryEstimation.Status.UNAVAILABLE);
        assertThat(e.unavailableReason()).contains("só 1 vaga");
        assertThat(e.shortLabel()).startsWith("Estimativa indisponível");
    }

    @Test
    void semNivelOuForaDeTecnologiaNaoEstima() {
        List<SalaryEstimation.Sample> samples = List.of(s("QA", "JUNIOR", "CLT", 3500, 3500),
                s("QA", "JUNIOR", "CLT", 3600, 3600), s("QA", "JUNIOR", "CLT", 3700, 3700));
        assertThat(SalaryEstimation.estimate("UNKNOWN", "QA", null, samples, 3).unavailableReason())
                .contains("nível");
        assertThat(SalaryEstimation.estimate(null, "QA", null, samples, 3).status())
                .isEqualTo(SalaryEstimation.Status.UNAVAILABLE);
        assertThat(SalaryEstimation.estimate("JUNIOR", "NON_TECH", null, samples, 3).unavailableReason())
                .contains("fora de tecnologia");
    }

    @Test
    void outlierEDescartadoComAviso() {
        List<SalaryEstimation.Sample> samples = new ArrayList<>();
        for (int v : new int[] {3500, 3600, 3700, 3800, 3900, 4000}) {
            samples.add(s("SOFTWARE", "JUNIOR", "CLT", v, v));
        }
        samples.add(s("SOFTWARE", "JUNIOR", null, 25000, 25000));
        SalaryEstimation.Estimate e = SalaryEstimation.estimate("JUNIOR", "SOFTWARE", null, samples, 3);

        assertThat(e.sampleSize()).isEqualTo(6);
        assertThat(e.marketMax()).isLessThan(5000);
        assertThat(e.notes()).anyMatch(n -> n.contains("fora do padrão"));
    }

    @Test
    void estagioUsaSoAmostrasDeEstagio() {
        List<SalaryEstimation.Sample> samples = List.of(
                s("SOFTWARE", "INTERN", "ESTAGIO", 1800, 1800),
                s("DATA", "JUNIOR", "ESTAGIO", 2200, 2200),
                s("QA", "INTERN", null, 2000, 2000),
                s("SOFTWARE", "JUNIOR", "CLT", 4000, 4000));
        SalaryEstimation.Estimate e = SalaryEstimation.estimate("INTERN", "SOFTWARE", null, samples, 3);
        assertThat(e.sampleSize()).isEqualTo(3);
        assertThat(e.marketMax()).isLessThan(2500);
    }

    @Test
    void percentilComInterpolacao() {
        assertThat(SalaryEstimation.percentile(List.of(1000, 2000, 3000, 4000, 5000), 0.5)).isEqualTo(3000.0);
        assertThat(SalaryEstimation.percentile(List.of(1000, 2000), 0.25)).isEqualTo(1250.0);
        assertThat(SalaryEstimation.percentile(List.of(4200), 0.75)).isEqualTo(4200.0);
    }
}
