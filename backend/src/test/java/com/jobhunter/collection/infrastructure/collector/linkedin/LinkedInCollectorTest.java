package com.jobhunter.collection.infrastructure.collector.linkedin;

import com.jobhunter.shared.http.SafeHttpClient;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LinkedInCollectorTest {
    private static final String SEARCH = "https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search"
            + "?keywords=desenvolvedor%20java&location=Brazil&f_TPR=r1209600&start=0";

    @Test
    void dataDePublicacaoEODiaNoBrasil() {
        Instant published = LinkedInCollector.parseDate("2026-11-24");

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

    private static List<String> searchUrlsUsed(int cardsPerPage, int runs) throws Exception {
        List<String> searches = new ArrayList<>();
        SafeHttpClient http = Mockito.mock(SafeHttpClient.class);
        Mockito.when(http.get(ArgumentMatchers.anyString(), ArgumentMatchers.anyBoolean()))
                .thenAnswer(call -> {
                    String url = call.getArgument(0);
                    if (url.contains("/jobPosting/")) {
                        return "<div class=\"show-more-less-html__markup\">APIs REST com Java e Spring Boot.</div>";
                    }
                    searches.add(url);
                    return cards(cardsPerPage);
                });
        LinkedInCollector collector = new LinkedInCollector(http);
        JobSource source = new JobSource(UUID.randomUUID(),
                "LinkedIn: teste", SourceType.LINKEDIN, SEARCH, 3600);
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
        List<String> searches = searchUrlsUsed(10, 5);

        assertThat(searches).extracting(LinkedInCollector::windowSeconds)
                .containsExactly(1_209_600L, 86_400L, 86_400L, 86_400L, 1_209_600L);
    }

    @Test
    void buscaQueNaoEncheAsPaginasUsaSempreAJanelaCompleta() throws Exception {
        List<String> searches = searchUrlsUsed(3, 3);

        assertThat(searches).extracting(LinkedInCollector::windowSeconds)
                .containsExactly(1_209_600L, 1_209_600L, 1_209_600L);
    }
}

