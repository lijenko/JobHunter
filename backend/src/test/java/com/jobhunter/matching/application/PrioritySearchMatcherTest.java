package com.jobhunter.matching.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PrioritySearchMatcherTest {

    private static final MatchProfileProperties PROFILE = new MatchProfileProperties(
            List.of("Java", "Spring Boot", "TypeScript", "Node.js", "PostgreSQL", "AWS", "Docker", "Kubernetes"),
            List.of(), List.of(), List.of(), List.of());

    private final PrioritySearchMatcher matcher = new PrioritySearchMatcher(
            new PrioritySearchProperties(null, null, null, null, null, null), PROFILE);

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Trainee Tech                                     | F1RST Tecnologia e Inovação",
            "Graduate Program - Technology                    | Mastercard",
            "Early Career Software Engineer                   | Visa",
            "Software Engineer, New Grad                      | Google",
            "SDE I, AWS                                       | Amazon Web Services (AWS)",
            "Software Development Engineer I                  | Amazon",
            "Software Engineer I                              | Microsoft",
            "Engenharia de Software Júnior - Python/AWS       | Itaú Unibanco",
            "ANL ENGENHARIA TI JR - DADOS                     | Itaú Unibanco",
            "Analista de Sistemas Jr                          | BTG Pactual",
            "Desenvolvedor Júnior                             | Mercado Livre",
            "Engenheiro(a) de Software I                      | Nubank",
            "Analista de Dados Júnior                         | Santander",
    })
    void reconheceVagasDeTecnologiaDaBuscaPrioritaria(String title, String company) {
        assertThat(matcher.matches(title, null, company, 70)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // empresa fora da lista
            "Programa de Trainee Tech 2026            | Ambev",
            "Software Engineer I                      | Revisa Consultoria",
            "Desenvolvedor Júnior                     | Amazonas Energia",
            // nível fora do filtro
            "Senior Software Engineer                 | Nubank",
            "Software Engineer II                     | Microsoft",
            "SDE II                                   | Amazon",
            "Estágio em Tecnologia                    | Itaú Unibanco",
            "Programa Aprendiz - Vagas para todo o Brasil | Itaú Unibanco",
            "Undergraduate Intern                     | Google",
            "Analista de Sistemas Pleno               | Santander",
            // júnior em empresa-alvo, mas fora de tecnologia
            "ANL OPER ATACADO JR                      | Itaú Unibanco",
            "ANL ATENDIMENTO HOME BROKER JR           | Itaú Unibanco",
            "Analista de FP&A Júnior                  | Itaú Unibanco",
            "Analista de automação júnior - Mercado envios | Mercado Livre",
            "Analista Junior de Qualidade e Inventário - Mercado Envios | Mercado Livre",
            "Analista Júnior de Aquisição e Pagamentos - Mercado Envios | Mercado Livre",
    })
    void ignoraVagasForaDoFiltro(String title, String company) {
        assertThat(matcher.matches(title, null, company, 70)).isFalse();
    }

    @Test
    void exigeScoreMinimo() {
        assertThat(matcher.matches("Desenvolvedor Júnior", null, "Nubank", 59)).isFalse();
        assertThat(matcher.matches("Desenvolvedor Júnior", null, "Nubank", 60)).isTrue();
        assertThat(matcher.matches("Desenvolvedor Júnior", null, "Nubank", null)).isFalse();
    }

    @Test
    void programaGenericoPrecisaDeSinalDeTecnologiaNaDescricao() {
        assertThat(matcher.matches("Programa de Trainee 2026", null, "Santander", 70)).isFalse();
        assertThat(matcher.matches("Programa de Trainee 2026",
                "Trilhas de negócios, marketing e operações.", "Santander", 70)).isFalse();
        assertThat(matcher.matches("Programa de Trainee 2026",
                "Trilhas de tecnologia, dados e produtos digitais.", "Santander", 70)).isTrue();
    }

    @Test
    void tituloSemSinalExigeDuasTecnologiasDoPerfilNaDescricao() {
        assertThat(matcher.matches("Analista Júnior", "Excel avançado e Power BI.", "Itaú", 70)).isFalse();
        assertThat(matcher.matches("Analista Júnior", "Atuará com Java, Spring Boot e AWS.", "Itaú", 70)).isTrue();
    }
}