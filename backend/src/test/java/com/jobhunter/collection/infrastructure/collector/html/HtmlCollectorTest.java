package com.jobhunter.collection.infrastructure.collector.html;

import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.shared.http.SafeHttpClient;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Título das vagas em fontes HTML (sem rede): o texto do cartão não pode virar título. */
class HtmlCollectorTest {

    private static final String LIST_URL = "https://trainees.example.com/vagas";
    private static final String JOB_URL = "https://trainees.example.com/2026/11/16/trainee-sotreq-2027/";

    /** Cartão no formato do oTrainee: empresa, cursos e uma contagem regressiva que muda a cada dia. */
    private static String listing(String countdown) {
        return """
                <html><body>
                <a href="/sobre">Sobre o site de vagas</a>
                <a href="/2026/11/16/trainee-sotreq-2027/" class="cartao">
                  <span class="cartao-txt"><b>Grupo Sotreq</b><small>Formados de dez/2024 a dez/2026 · 9 cursos aceitos</small>
                  <span class="selo">%s</span></span></a>
                </body></html>
                """.formatted(countdown);
    }

    private static final String JOB_PAGE = """
            <html><body><main><article>
              <header><h1>Programa Trainee Sotreq 2027</h1></header>
              <p>Atuação em tecnologia e engenharia, com Java e SQL.</p>
            </article></main></body></html>
            """;

    private static final String CONFIG = "regex:trainees\\.example\\.com/\\d{4}/\\d{2}/\\d{2}/|details|location=Brasil|title=slug";

    private final SafeHttpClient http = mock(SafeHttpClient.class);
    private final HtmlCollector collector = new HtmlCollector(http);

    private static JobSource source(String configuration) {
        JobSource source = new JobSource(UUID.randomUUID(), "Trainees: vagas", SourceType.HTML, LIST_URL, 900);
        source.setConfiguration(configuration);
        return source;
    }

    private ExternalJob single(JobSource source) {
        CollectionResult result = collector.collect(source);
        assertThat(result.success()).isTrue();
        assertThat(result.jobs()).hasSize(1);
        return result.jobs().get(0);
    }

    @Test
    void tituloVemDaPaginaDaVagaEFicaIgualNasColetasSeguintes() throws Exception {
        when(http.get(eq(JOB_URL), anyBoolean())).thenReturn(JOB_PAGE);
        JobSource source = source(CONFIG);

        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn(listing("Fecha em 8 dias"));
        ExternalJob first = single(source);
        assertThat(first.title()).isEqualTo("Programa Trainee Sotreq 2027");
        assertThat(first.description()).contains("Java e SQL");
        assertThat(first.location()).isEqualTo("Brasil");
        assertThat(first.applyUrl()).isEqualTo(JOB_URL);

        // No dia seguinte a contagem regressiva do cartão mudou: o título continua o mesmo
        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn(listing("Fecha em 7 dias"));
        ExternalJob second = single(source);
        assertThat(second.title()).isEqualTo("Programa Trainee Sotreq 2027");
        // A página da vaga já foi lida: não é buscada de novo
        verify(http, times(1)).get(eq(JOB_URL), anyBoolean());
    }

    @Test
    void semAPaginaDaVagaOTituloVemDoLinkENaoDoTextoDoCartao() throws Exception {
        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn(listing("Fecha em 8 dias"));
        when(http.get(eq(JOB_URL), anyBoolean())).thenThrow(new IOException("HTTP 503"));

        ExternalJob job = single(source(CONFIG));

        assertThat(job.title()).isEqualTo("Trainee Sotreq 2027");
        assertThat(job.description()).isNull();
    }

    @Test
    void cabecalhoDentroDoLinkTemPrecedenciaSobreOTextoInteiro() throws Exception {
        // Formato do InfoJobs: o título fica num <h2> dentro do link
        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn("""
                <html><body><a href="/vaga-de-analista-desenvolvedor-junior-em-sao-paulo__12240739.aspx">
                <h2 class="js_vacancyTitle"> Analista Desenvolvedor Júnior </h2><span>Empresa confidencial · São Paulo</span>
                </a></body></html>
                """);

        ExternalJob job = single(source("/vaga-de-"));

        assertThat(job.title()).isEqualTo("Analista Desenvolvedor Júnior");
        assertThat(job.applyUrl())
                .isEqualTo("https://trainees.example.com/vaga-de-analista-desenvolvedor-junior-em-sao-paulo__12240739.aspx");
    }

    @Test
    void tituloAPartirDoSlugDoLink() {
        assertThat(HtmlCollector.slugTitle("https://otrainee.com.br/2026/11/16/trainee-sotreq-2027/"))
                .isEqualTo("Trainee Sotreq 2027");
        assertThat(HtmlCollector.slugTitle("https://site.com/vagas/analista_de_sistemas-jr.html"))
                .isEqualTo("Analista De Sistemas Jr");
        assertThat(HtmlCollector.slugTitle("https://site.com/")).isNull();
    }

    @Test
    void tituloVemDoElementoDeTituloDoCartaoQuandoNaoHaPaginaDeDetalhe() throws Exception {
        // Formato real do site de carreiras da CloudWalk (a página da vaga responde 404 a acesso direto)
        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn("""
                <html><body><a href="/jobs">work with us</a>
                <a href="/jobs/backend-engineer-authentication-AbC123"><div class="jobs-webflow_cardBody__QG4Jj">
                <p class="jobs-webflow_cardTitle__Ysnik">Backend Engineer – Authentication</p>
                <div><p class="jobs-webflow_cardMeta__SWzdL">Brasil, BRA · Full time</p><span class="jobs-webflow_tag__eXoaI">Technology</span></div>
                </div><span class="jobs-webflow_apply__tYjx_">Apply</span></a></body></html>
                """);

        ExternalJob job = single(source("regex:trainees\\.example\\.com/jobs/[^/?#]+|location=Brasil"));

        assertThat(job.title()).isEqualTo("Backend Engineer – Authentication");
        assertThat(job.description()).isNull();
        assertThat(job.applyUrl()).isEqualTo("https://trainees.example.com/jobs/backend-engineer-authentication-AbC123");
        verify(http, times(1)).get(org.mockito.ArgumentMatchers.anyString(), anyBoolean());
    }

    private static String infoJobsPage(String... ids) {
        StringBuilder html = new StringBuilder("<html><body>");
        for (String id : ids) {
            html.append("<a href=\"/vaga-de-desenvolvedor-junior__").append(id).append(".aspx\">")
                    .append("<h2>Desenvolvedor Júnior ").append(id).append("</h2></a>");
        }
        return html.append("</body></html>").toString();
    }

    @Test
    void leAsPaginasSeguintesAteNaoHaverVagasNovas() throws Exception {
        String search = "https://trainees.example.com/empregos.aspx?palabra=dev";
        when(http.get(eq(search), anyBoolean())).thenReturn(infoJobsPage("1", "2"));
        when(http.get(eq(search + "&Page=2"), anyBoolean())).thenReturn(infoJobsPage("3"));
        // Além da última página o site devolve a listagem sem vagas
        when(http.get(eq(search + "&Page=3"), anyBoolean())).thenReturn(infoJobsPage());
        JobSource source = new JobSource(UUID.randomUUID(), "InfoJobs: dev", SourceType.HTML, search, 900);
        source.setConfiguration("/vaga-de-|pages=5|pageParam=Page");

        CollectionResult result = collector.collect(source);

        assertThat(result.success()).isTrue();
        assertThat(result.jobs()).extracting(ExternalJob::title)
                .containsExactly("Desenvolvedor Júnior 1", "Desenvolvedor Júnior 2", "Desenvolvedor Júnior 3");
        verify(http, times(0)).get(eq(search + "&Page=4"), anyBoolean());
    }

    @Test
    void semParametroDePaginaLeSoAPrimeira() throws Exception {
        when(http.get(eq(LIST_URL), anyBoolean())).thenReturn(infoJobsPage("1", "2"));
        JobSource source = source("/vaga-de-|pages=5");

        assertThat(collector.collect(source).jobs()).hasSize(2);
        verify(http, times(1)).get(org.mockito.ArgumentMatchers.anyString(), anyBoolean());
    }
}

