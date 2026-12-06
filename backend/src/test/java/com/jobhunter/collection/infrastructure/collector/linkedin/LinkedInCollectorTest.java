package com.jobhunter.collection.infrastructure.collector.linkedin;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class LinkedInCollectorTest {

    private static final String SEARCH = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search"
            + "?keywords=desenvolvedor%20java&location=Brazil&f_TPR=r1209600&start=0";

    @Test
    void dataDePublicacaoEODiaNoBrasil() {
        Instant published = LinkedInCollector.parseDate("2026-11-24");

        // Meia-noite UTC seria 21h do dia 23 em São Paulo: a vaga de hoje pareceria de ontem
        assertThat(published.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(published).isEqualTo(Instant.parse("2026-11-24T03:00:00Z"));
        assertThat(LinkedInCollector.parseDate("ontem")).isNull();
        assertThat(LinkedInCollector.parseDate(null)).isNull();
    }

    @Test
    void varreduraRecenteTrocaSoAJanelaDaBusca() {
        assertThat(LinkedInCollector.windowSeconds(SEARCH)).isEqualTo(1_209_600);
        assertThat(LinkedInCollector.withWindow(SEARCH, LinkedInCollector.RECENT_WINDOW_SECONDS))
                .isEqualTo(SEARCH.replace("f_TPR=r1209600", "f_TPR=r86400"));
    }

    @Test
    void buscaSemJanelaNaoMuda() {
        String semJanela = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords=java&start=0";
        assertThat(LinkedInCollector.windowSeconds(semJanela)).isZero();
        assertThat(LinkedInCollector.withWindow(semJanela, LinkedInCollector.RECENT_WINDOW_SECONDS)).isEqualTo(semJanela);
    }

    // ── Ciclo de varreduras (cliente HTTP simulado) ──

    private static String cards(int count) {
        StringBuilder html = new StringBuilder("<ul>");
        for (int i = 1; i <= count; i++) {
            html.append("<li><div class=\"base-card\" data-entity-urn=\"urn:li:jobPosting:100").append(i).append("\">")
                    .append("<a class=\"base-card__full-link\" href=\"https://br.linkedin.com/jobs/view/dev-100").append(i)
                    .append("?trk=x\"></a><h3 class=\"base-search-card__title\">Desenvolvedor Júnior ").append(i).append("</h3>")
                    .append("<h4 class=\"base-search-card__subtitle\">Empresa</h4>")
                    .append("<span class=\"job-search-card__location\">São Paulo, SP</span>")
                    .append("<time datetime=\"2026-11-24\"></time></div></li>");
        }
        return html.append("</ul>").toString();
    }

    /** Coleta {@code runs} vezes uma busca de 1 página e devolve as URLs de busca usadas. */
    private static java.util.List<String> searchUrlsUsed(int cardsPerPage, int runs) throws Exception {
        java.util.List<String> searches = new java.util.ArrayList<>();
        com.jobhunter.shared.http.SafeHttpClient http = org.mockito.Mockito.mock(com.jobhunter.shared.http.SafeHttpClient.class);
        org.mockito.Mockito.when(http.get(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenAnswer(call -> {
                    String url = call.getArgument(0);
                    if (url.contains("/jobPosting/")) {
                        return "<div class=\"show-more-less-html__markup\">APIs REST com Java e Spring Boot.</div>";
                    }
                    searches.add(url);
                    return cards(cardsPerPage);
                });
        LinkedInCollector collector = new LinkedInCollector(http);
        com.jobhunter.source.domain.JobSource source = new com.jobhunter.source.domain.JobSource(java.util.UUID.randomUUID(),
                "LinkedIn: teste", com.jobhunter.source.domain.SourceType.LINKEDIN, SEARCH, 3600);
        source.setConfiguration("pages=1");
        for (int i = 0; i < runs; i++) {
            var result = collector.collect(source);
            assertThat(result.success()).isTrue();
            assertThat(result.jobs()).hasSize(cardsPerPage);
        }
        return searches;
    }

    @Test
    void buscaQueEncheAsPaginasAlternaComAJanelaDe24Horas() throws Exception {
        java.util.List<String> searches = searchUrlsUsed(10, 5);

        assertThat(searches).extracting(LinkedInCollector::windowSeconds)
                .containsExactly(1_209_600L, 86_400L, 86_400L, 86_400L, 1_209_600L);
    }

    @Test
    void buscaQueNaoEncheAsPaginasUsaSempreAJanelaCompleta() throws Exception {
        java.util.List<String> searches = searchUrlsUsed(3, 3);

        assertThat(searches).extracting(LinkedInCollector::windowSeconds)
                .containsExactly(1_209_600L, 1_209_600L, 1_209_600L);
    }
}

