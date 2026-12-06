package com.jobhunter.collection.infrastructure.collector.ashby;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.domain.ExternalJob;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AshbyCollectorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    /** Formato real da API pública do Ashby (campos conferidos no quadro do Nubank em 24/11/2026). */
    private static final String BOARD = """
            {"apiVersion":"1","jobs":[
              {"id":"c004572e-3438-4200-a86d-1c3b64acb6ac","title":"Software Engineer I ","location":"São Paulo",
               "isListed":true,"isRemote":false,"workplaceType":"Hybrid","publishedAt":"2026-11-18T13:23:23.426+00:00",
               "jobUrl":"https://jobs.ashbyhq.com/nubank/c004572e","applyUrl":"https://jobs.ashbyhq.com/nubank/c004572e/application",
               "address":{"postalAddress":{"addressLocality":"São Paulo","addressCountry":"Brazil"}},
               "descriptionHtml":"<p>ignorado</p>","descriptionPlain":"APIs com Kotlin e Clojure."},
              {"id":"2","title":"Security Engineer","location":"Miami","isListed":true,"isRemote":true,
               "publishedAt":"2026-11-20T10:00:00Z","jobUrl":"https://jobs.ashbyhq.com/nubank/2",
               "address":{"postalAddress":{"addressCountry":"United States"}},
               "descriptionHtml":"<p>Threat <b>modeling</b></p>"},
              {"id":"3","title":"Vaga oculta","isListed":false,"jobUrl":"https://jobs.ashbyhq.com/nubank/3"},
              {"id":"4","title":"Sem link"}
            ]}
            """;

    @Test
    void leAsVagasListadasDoQuadro() throws Exception {
        List<ExternalJob> jobs = AshbyCollector.parse(BOARD, mapper);

        assertThat(jobs).hasSize(2);
        ExternalJob first = jobs.get(0);
        assertThat(first.externalId()).isEqualTo("c004572e-3438-4200-a86d-1c3b64acb6ac");
        assertThat(first.title()).isEqualTo("Software Engineer I");
        assertThat(first.location()).isEqualTo("São Paulo, Brazil — Híbrido");
        assertThat(first.description()).isEqualTo("APIs com Kotlin e Clojure.");
        assertThat(first.applyUrl()).isEqualTo("https://jobs.ashbyhq.com/nubank/c004572e/application");
        assertThat(first.sourceUrl()).isEqualTo("https://jobs.ashbyhq.com/nubank/c004572e");
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-11-18T13:23:23.426Z"));
        assertThat(first.companyName()).isNull(); // a empresa é a da fonte

        // Sem descrição em texto: usa o HTML; o país entra no local para o filtro de vagas no exterior
        ExternalJob second = jobs.get(1);
        assertThat(second.description()).isEqualTo("Threat modeling");
        assertThat(second.location()).isEqualTo("Miami, United States — Remoto");
        assertThat(second.applyUrl()).isEqualTo("https://jobs.ashbyhq.com/nubank/2");
    }

    @Test
    void respostaSemListaDeVagasFalhaComMensagemClara() {
        assertThatThrownBy(() -> AshbyCollector.parse("{\"error\":\"not found\"}", mapper))
                .hasMessageContaining("Ashby");
    }
}

