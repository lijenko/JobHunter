package com.jobhunter.matching.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class AffirmativeActionFilterTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Analista de FP&A Júnior - Exclusiva para Pessoas com Deficiência",
            "ANL ATENDIMENTO HOME BROKER JR (Exclusiva para PCD)",
            "Analista de Sistemas Júnior Java - Exclusiva para Mulheres PcD",
            "Early Career Software Engineer, People with Disabilities",
            "Desenvolvedora Júnior - Vaga afirmativa para mulheres",
            "Programa Mulheres na Tecnologia",
            "Analista de Pricing Jr. - Vaga Afirmativa Pessoa com Deficiência",
            "Desenvolvedor Júnior - Vaga afirmativa LGBTQIA+",
            "Analista de Dados Jr - Vaga afirmativa para mulheres negras",
    })
    void excluiVagasRestritasPeloTitulo(String title) {
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup(title, null)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Desenvolvedor Júnior - Vaga afirmativa para pessoas negras",
            "Analista de Dados Jr - Exclusiva para pessoas pretas e pardas",
            "Software Engineer I",
            "Analista de Transportes Júnior",
    })
    void mantemVagasElegiveisPeloTitulo(String title) {
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup(title, null)).isFalse();
    }

    @Test
    void avaliaApenasTrechosDeExclusividadeNaDescricao() {
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Esta vaga é exclusiva para pessoas com deficiência. Requisitos: Java.")).isTrue();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Processo seletivo afirmativo destinado a mulheres.")).isTrue();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Todas as vagas estão abertas para pessoas com deficiência. Valorizamos mulheres na tecnologia.")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Vaga afirmativa para pessoas negras (pretas e pardas).")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Esta vaga também é destinada a pessoas com deficiência.")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Analista de Contabilidade Junior",
                "Auxílio excepcional destinado a mães e pais de filhos com deficiência. "
                        + "Descontos exclusivos em produtos e serviços para colaboradores.")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Backend Júnior",
                "Valorizamos a diversidade, além de contarmos com oportunidades afirmativas para pessoas "
                        + "com deficiência e mulheres.")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("AI Developer - Junior",
                "Todas as vagas da empresa são destinadas também para pessoas com deficiência.")).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup(
                "Engenharia de Software JR - (Preferencialmente para Pessoas com Deficiência)", null)).isFalse();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Desenvolvedor Júnior",
                "Esta vaga é exclusiva para pessoas com deficiência. Não é necessário inglês.")).isTrue();
        assertThat(AffirmativeActionFilter.isRestrictedToIneligibleGroup("Engenharia de Software Júnior",
                "Descontos exclusivos em nossos produtos financeiros Licença maternidade e paternidade estendida. "
                        + "Sinta-se à vontade para se candidatar em vagas sinalizadas como exclusivas ou não "
                        + "para pessoas com deficiência. Somos comprometidos com a inclusão.")).isFalse();
    }
}
