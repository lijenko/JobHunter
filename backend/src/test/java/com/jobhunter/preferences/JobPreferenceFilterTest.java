package com.jobhunter.preferences;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.preferences.application.JobPreferenceFilter;
import com.jobhunter.preferences.application.JobPreferenceFilter.Rule;
import com.jobhunter.preferences.domain.JobPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JobPreferenceFilterTest {

    /** Regras no estilo do dono: júnior/trainee, São Paulo (com região metropolitana), afirmativas para pessoas negras. */
    private final JobPreferences defaults = new JobPreferences(1, EnumSet.of(Seniority.TRAINEE, Seniority.JUNIOR), true,
            EnumSet.of(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE), true, List.of("São Paulo"), true,
            JobPreferences.RemoteScope.BRAZIL, EnumSet.of(AffirmativeGroup.BLACK_BROWN),
            EnumSet.complementOf(EnumSet.of(CareerTrack.NON_TECH)), false, 60, List.of(), List.of());

    private static final int SCORE = 80;

    private Job job(String title, Seniority seniority, WorkMode mode, String location) {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(), "x", title, "https://x", "h", "c");
        job.setSeniority(seniority);
        job.setWorkMode(mode);
        job.setLocation(location);
        job.setCareerTrack(CareerTrack.BACKEND.name());
        job.setOpportunityType("ENGINEERING");
        return job;
    }

    private List<Rule> rules(Job job, JobPreferences p) {
        return JobPreferenceFilter.evaluate(job, "Empresa", SCORE, p).rejections().stream()
                .map(JobPreferenceFilter.Rejection::rule).toList();
    }

    private JobPreferences with(java.util.function.UnaryOperator<Builder> change) {
        return change.apply(new Builder(defaults)).build();
    }

    @Test
    void vagaJuniorHibridaEmSaoPauloPassaNoPadrao() {
        assertThat(rules(job("Desenvolvedor Java Júnior", Seniority.JUNIOR, WorkMode.HYBRID, "São Paulo, SP"), defaults))
                .isEmpty();
    }

    @Test
    void nivelForaDasPreferenciasEscondeComMotivo() {
        Job pleno = job("Desenvolvedor Java Pleno", Seniority.MID, WorkMode.REMOTE, "Brasil");
        var result = JobPreferenceFilter.evaluate(pleno, "Empresa", SCORE, defaults);
        assertThat(result.passes()).isFalse();
        assertThat(result.reason()).isEqualTo("Nível Pleno não selecionado");
    }

    @Test
    void nivelNaoIdentificadoDependeDaOpcao() {
        Job semNivel = job("Desenvolvedor Java", Seniority.UNKNOWN, WorkMode.REMOTE, "Brasil");
        assertThat(rules(semNivel, defaults)).isEmpty();
        assertThat(rules(semNivel, with(b -> b.includeUnknownSeniority(false)))).containsExactly(Rule.SENIORITY);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "HYBRID  | São Paulo, São Paulo, Brasil | true",
            "HYBRID  | Barueri, SP                  | true",
            "ONSITE  | Osasco - SP                  | true",
            "HYBRID  | Campinas, São Paulo          | false",
            "HYBRID  | Rio de Janeiro, RJ           | false",
            "ONSITE  | Curitiba, Paraná, Brasil     | false",
            "HYBRID  | Brasil                       | true",
            "UNKNOWN | Belo Horizonte, MG           | false",
            "UNKNOWN | São Paulo, SP                | true",
            "UNKNOWN | Remoto                       | true",
            "REMOTE  | Rio de Janeiro, RJ           | true",
            "REMOTE  | Lisbon, Portugal             | false",
            "HYBRID  | London, United Kingdom       | false",
    })
    void localEModalidade(WorkMode mode, String location, boolean visible) {
        assertThat(rules(job("Desenvolvedor Júnior", Seniority.JUNIOR, mode, location), defaults).isEmpty())
                .as(mode + " em " + location).isEqualTo(visible);
    }

    @Test
    void regiaoMetropolitanaPodeSerDesligada() {
        Job barueri = job("Dev Júnior", Seniority.JUNIOR, WorkMode.HYBRID, "Barueri, SP");
        assertThat(rules(barueri, with(b -> b.includeMetroRegion(false)))).containsExactly(Rule.LOCATION);
    }

    @Test
    void modalidadeDesmarcada() {
        Job presencial = job("Dev Júnior", Seniority.JUNIOR, WorkMode.ONSITE, "São Paulo, SP");
        assertThat(rules(presencial, with(b -> b.workModes(EnumSet.of(WorkMode.REMOTE, WorkMode.HYBRID)))))
                .containsExactly(Rule.WORK_MODE);
    }

    @Test
    void remotoNoExteriorSoComQualquerPais() {
        Job exterior = job("Software Engineer Junior", Seniority.JUNIOR, WorkMode.REMOTE, "United States");
        assertThat(rules(exterior, defaults)).containsExactly(Rule.LOCATION);
        assertThat(rules(exterior, with(b -> b.remoteScope(JobPreferences.RemoteScope.ANYWHERE)))).isEmpty();
    }

    @Test
    void vagasAfirmativasSeguemOsGruposMarcados() {
        Job pardas = job("Dev Júnior - Vaga afirmativa para pessoas pretas e pardas", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        Job pcd = job("Dev Júnior - Exclusiva para PCD", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        Job mulheres = job("Dev Júnior - Vaga afirmativa para mulheres", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");

        assertThat(rules(pardas, defaults)).isEmpty();
        assertThat(rules(pcd, defaults)).containsExactly(Rule.AFFIRMATIVE);
        assertThat(rules(mulheres, defaults)).containsExactly(Rule.AFFIRMATIVE);

        JobPreferences comPcd = with(b -> b.eligibleGroups(EnumSet.of(AffirmativeGroup.BLACK_BROWN, AffirmativeGroup.PCD)));
        assertThat(rules(pcd, comPcd)).isEmpty();

        JobPreferences nenhum = with(b -> b.eligibleGroups(EnumSet.noneOf(AffirmativeGroup.class)));
        assertThat(rules(pardas, nenhum)).containsExactly(Rule.AFFIRMATIVE);
        assertThat(rules(job("Dev Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil"), nenhum)).isEmpty();
    }

    @Test
    void areaOperacionalPalavrasEEmpresas() {
        Job dados = job("Analista de Dados Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        dados.setCareerTrack(CareerTrack.DATA.name());
        assertThat(rules(dados, with(b -> b.tracks(EnumSet.of(CareerTrack.BACKEND, CareerTrack.DEVOPS)))))
                .containsExactly(Rule.AREA);

        Job suporte = job("Analista de Suporte Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        suporte.setOpportunityType("OPERATIONAL");
        assertThat(rules(suporte, defaults)).isEmpty();
        assertThat(rules(suporte, with(b -> b.hideOperational(true)))).containsExactly(Rule.OPERATIONAL);

        Job php = job("Desenvolvedor PHP Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        assertThat(rules(php, with(b -> b.excludedKeywords(List.of("php"))))).containsExactly(Rule.KEYWORD);
        assertThat(rules(job("Desenvolvedor Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil"),
                with(b -> b.excludedKeywords(List.of("php"))))).isEmpty();

        assertThat(JobPreferenceFilter.evaluate(php, "Consultoria XPTO Ltda", SCORE,
                with(b -> b.excludedCompanies(List.of("xpto")))).rejections())
                .extracting(JobPreferenceFilter.Rejection::rule).containsExactly(Rule.COMPANY);
    }

    @Test
    void scoreMinimoEVariasRegrasAoMesmoTempo() {
        Job ruim = job("Desenvolvedor Pleno - Exclusiva para PCD", Seniority.MID, WorkMode.ONSITE, "Recife, PE");
        var result = JobPreferenceFilter.evaluate(ruim, "Empresa", 40, defaults);
        assertThat(result.rejections()).extracting(JobPreferenceFilter.Rejection::rule)
                .containsExactly(Rule.SCORE, Rule.SENIORITY, Rule.LOCATION, Rule.AFFIRMATIVE);
        assertThat(result.reason()).startsWith("Score 40 abaixo do mínimo 60; Nível Pleno não selecionado");
    }

    @Test
    void preFiltroIgnoraScoreMasAplicaAsDemaisRegras() {
        Job pleno = job("Desenvolvedor Pleno", Seniority.MID, WorkMode.REMOTE, "Brasil");
        assertThat(JobPreferenceFilter.hardRules(pleno, "Empresa", defaults).rejections())
                .extracting(JobPreferenceFilter.Rejection::rule).containsExactly(Rule.SENIORITY);
        Job junior = job("Desenvolvedor Júnior", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        assertThat(JobPreferenceFilter.hardRules(junior, "Empresa", defaults).passes()).isTrue();
        assertThat(JobPreferenceFilter.evaluate(junior, "Empresa", 10, defaults).rejections())
                .extracting(JobPreferenceFilter.Rejection::rule).containsExactly(Rule.SCORE);
    }

    @Test
    void padraoDeUsuarioNovoNaoPresumeGrupoNemCidade() {
        JobPreferences novo = JobPreferences.defaults();
        assertThat(novo.eligibleGroups()).isEmpty();
        assertThat(novo.onsiteLocations()).isEmpty();
        Job recife = job("Dev Júnior", Seniority.JUNIOR, WorkMode.ONSITE, "Recife, PE");
        assertThat(JobPreferenceFilter.evaluate(recife, "Empresa", SCORE, novo).passes()).isTrue();
        Job pardas = job("Dev Júnior - Vaga afirmativa para pessoas pretas e pardas", Seniority.JUNIOR, WorkMode.REMOTE, "Brasil");
        assertThat(JobPreferenceFilter.evaluate(pardas, "Empresa", SCORE, novo).rejections())
                .extracting(JobPreferenceFilter.Rejection::rule).containsExactly(Rule.AFFIRMATIVE);
    }
    /** Monta variações das preferências padrão nos testes. */
    private static final class Builder {
        private JobPreferences p;

        Builder(JobPreferences p) { this.p = p; }

        Builder includeUnknownSeniority(boolean v) {
            p = new JobPreferences(p.version(), p.seniorities(), v, p.workModes(), p.includeUnknownWorkMode(),
                    p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(), p.eligibleGroups(), p.tracks(),
                    p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder workModes(java.util.Set<WorkMode> v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), v, p.includeUnknownWorkMode(),
                    p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(), p.eligibleGroups(), p.tracks(),
                    p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder includeMetroRegion(boolean v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), v, p.remoteScope(), p.eligibleGroups(), p.tracks(),
                    p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder remoteScope(JobPreferences.RemoteScope v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), v, p.eligibleGroups(),
                    p.tracks(), p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder eligibleGroups(java.util.Set<AffirmativeGroup> v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(), v,
                    p.tracks(), p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder tracks(java.util.Set<CareerTrack> v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(),
                    p.eligibleGroups(), v, p.hideOperational(), p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder hideOperational(boolean v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(),
                    p.eligibleGroups(), p.tracks(), v, p.minScore(), p.excludedKeywords(), p.excludedCompanies());
            return this;
        }

        Builder excludedKeywords(List<String> v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(),
                    p.eligibleGroups(), p.tracks(), p.hideOperational(), p.minScore(), v, p.excludedCompanies());
            return this;
        }

        Builder excludedCompanies(List<String> v) {
            p = new JobPreferences(p.version(), p.seniorities(), p.includeUnknownSeniority(), p.workModes(),
                    p.includeUnknownWorkMode(), p.onsiteLocations(), p.includeMetroRegion(), p.remoteScope(),
                    p.eligibleGroups(), p.tracks(), p.hideOperational(), p.minScore(), p.excludedKeywords(), v);
            return this;
        }

        JobPreferences build() { return p; }
    }
}
