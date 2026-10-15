package com.jobhunter.collection.infrastructure.collector.gupy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.domain.ExternalJob;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GupyCollectorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String PAGE = """
            <html><head></head><body><div id="__next"></div>
            <script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"initialJobList":{
              "data":[
                {"id":12729775,"name":"Desenvolvedor Júnior ","careerPageName":"Vendemmia",
                 "jobUrl":"https://vendemmia.gupy.io/job/abc","city":"São Paulo","state":"São Paulo",
                 "workplaceType":"hybrid","publishedDate":"2026-10-15T13:18:20.136Z","description":"APIs e SQL"},
                {"id":2,"name":"Pessoa Desenvolvedora Mobile - Júnior","careerPageName":"SmartTravel",
                 "jobUrl":"https://smarttravel.gupy.io/job/def","city":"","state":"","workplaceType":"remote",
                 "publishedDate":"2026-09-16T15:10:05.358Z"},
                {"id":3,"careerPageName":"Sem título","jobUrl":"https://x.gupy.io/job/ghi"}
              ],
              "pagination":{"total":14,"limit":12,"offset":0}}}}}</script></body></html>
            """;

    @Test
    void leVagasDoNextDataDaPaginaDeBusca() throws Exception {
        GupyCollector.Page page = GupyCollector.parse(PAGE, mapper);

        assertThat(page.hasMore()).isTrue();
        assertThat(page.jobs()).hasSize(2);
        ExternalJob first = page.jobs().get(0);
        assertThat(first.externalId()).isEqualTo("12729775");
        assertThat(first.title()).isEqualTo("Desenvolvedor Júnior");
        assertThat(first.companyName()).isEqualTo("Vendemmia");
        assertThat(first.location()).isEqualTo("São Paulo — Híbrido");
        assertThat(first.publishedAt()).isNotNull();
        assertThat(page.jobs().get(1).location()).isEqualTo("Remoto");
    }

    @Test
    void ultimaPaginaNaoTemMais() throws Exception {
        String last = PAGE.replace("\"offset\":0", "\"offset\":12");
        assertThat(GupyCollector.parse(last, mapper).hasMore()).isFalse();
    }

    @Test
    void aceitaRespostaJsonNoFormatoAntigo() throws Exception {
        String json = """
                {"data":[{"id":1,"name":"Dev Java Jr","careerPageName":"Empresa","jobUrl":"https://e.gupy.io/job/1",
                          "city":"Campinas","state":"São Paulo","isRemoteWork":true}]}
                """;
        GupyCollector.Page page = GupyCollector.parse(json, mapper);
        assertThat(page.jobs()).singleElement()
                .satisfies(j -> assertThat(j.location()).isEqualTo("Campinas, São Paulo — Remoto"));
    }

    @Test
    void paginaSemNextDataFalhaComMensagemClara() {
        assertThatThrownBy(() -> GupyCollector.parse("<html>captcha</html>", mapper))
                .hasMessageContaining("__NEXT_DATA__");
    }

    @Test
    void converteEndpointsAntigosParaAPaginaDeBusca() {
        assertThat(GupyCollector.toPortalUrl(
                "https://employability-portal.gupy.io/api/v1/jobs?jobName=desenvolvedor%20junior&limit=100&offset=0"))
                .isEqualTo("https://portal.gupy.io/job-search/term=desenvolvedor%20junior");
        assertThat(GupyCollector.toPortalUrl(
                "https://employability-portal.gupy.io/api/v1/jobs?term=Ita%C3%BA%20Unibanco&limit=100&offset=0"))
                .isEqualTo("https://portal.gupy.io/job-search/term=Ita%C3%BA%20Unibanco");
        assertThat(GupyCollector.toPortalUrl("https://portal.api.gupy.io/api/job?name=qa%20junior&offset=0&limit=100"))
                .isEqualTo("https://portal.gupy.io/job-search/term=qa%20junior");
        assertThat(GupyCollector.toPortalUrl("https://portal.gupy.io/job-search/term=java"))
                .isEqualTo("https://portal.gupy.io/job-search/term=java");
    }
}
