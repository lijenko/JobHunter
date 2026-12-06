package com.jobhunter.collection.infrastructure.collector.workday;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WorkdayCollectorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private WorkdayCollector.Detail parse(String json) throws Exception {
        return WorkdayCollector.parseDetail(mapper.readTree(json));
    }

    /** Campos conferidos no detalhe do Workday da Accenture em 24/11/2026 (a listagem dela não traz locationsText). */
    @Test
    void detalheInformaDescricaoELocalComPais() throws Exception {
        WorkdayCollector.Detail detail = parse("""
                {"jobPostingInfo":{"title":"Banco de Talentos: Analista de Estratégia (Trainee) - 2026",
                  "jobDescription":"<p><b>Reinvente</b> com a Accenture</p><p>Tecnologia, nuvem e dados.</p>",
                  "location":"São Paulo - Sao Paulo","country":{"descriptor":"Brazil"},"remoteType":"Hybrid"}}
                """);

        assertThat(detail.description()).isEqualTo("Reinvente com a Accenture Tecnologia, nuvem e dados.");
        assertThat(detail.location()).isEqualTo("São Paulo - Sao Paulo, Brazil");
    }

    @Test
    void vagaNoExteriorLevaOPaisNoLocal() throws Exception {
        WorkdayCollector.Detail detail = parse("""
                {"jobPostingInfo":{"jobDescription":"<p>Procure to Pay</p>","location":"Krakow",
                  "country":{"descriptor":"Poland"}}}
                """);

        assertThat(detail.location()).isEqualTo("Krakow, Poland");
    }

    @Test
    void naoRepeteOPaisNemInventaLocal() throws Exception {
        assertThat(parse("""
                {"jobPostingInfo":{"location":"Remote - Brazil","country":{"descriptor":"Brazil"}}}
                """).location()).isEqualTo("Remote - Brazil");
        assertThat(parse("""
                {"jobPostingInfo":{"country":{"descriptor":"Brazil"}}}
                """).location()).isEqualTo("Brazil");

        WorkdayCollector.Detail vazio = parse("{\"jobPostingInfo\":{\"jobDescription\":\"  \"}}");
        assertThat(vazio.description()).isNull();
        assertThat(vazio.location()).isNull();
        assertThat(parse("{}").location()).isNull();
    }
}

