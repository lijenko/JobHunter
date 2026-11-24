package com.jobhunter.collection.infrastructure.collector.vagascom;

import com.jobhunter.collection.application.JobCollector;
import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.shared.http.SafeHttpClient;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para o site Vagas.com.br (HTML estático, sem necessidade de JavaScript).
 * Endpoint esperado: https://www.vagas.com.br/vagas-de-{termo}
 *
 * <p>A busca é paginada com {@code ?pagina=N} (40 vagas por página). Quantidade de páginas: {@code pages=N}
 * na configuração da fonte (padrão 3, máximo 10); a coleta para quando uma página não traz vagas novas.</p>
 */
@Component
public class VagasComCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(VagasComCollector.class);
    private static final String BASE_URL = "https://www.vagas.com.br";
    private static final int DEFAULT_PAGES = 3;
    private static final int MAX_PAGES = 10;
    private static final long PAGE_DELAY_MS = 800;
    private static final java.util.regex.Pattern PAGES = java.util.regex.Pattern.compile("pages\\s*=\\s*(\\d+)");

    private final SafeHttpClient httpClient;

    public VagasComCollector(SafeHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.VAGAS_COM;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            int pages = resolvePages(source.getConfiguration());
            java.util.Map<String, ExternalJob> byKey = new java.util.LinkedHashMap<>();
            for (int page = 1; page <= pages; page++) {
                String html;
                try {
                    html = httpClient.get(pageUrl(source.getEndpointUrl(), page), true);
                } catch (java.io.IOException e) {
                    if (byKey.isEmpty()) {
                        throw e;
                    }
                    // Página posterior indisponível: fica com o que já foi coletado
                    log.warn("Vagas.com: página {} de '{}' falhou ({}); seguindo com {} vagas",
                            page, source.getName(), e.getMessage(), byKey.size());
                    break;
                }
                List<ExternalJob> pageJobs = parse(html);
                int before = byKey.size();
                for (ExternalJob job : pageJobs) {
                    byKey.putIfAbsent(job.externalId() != null ? job.externalId() : job.applyUrl(), job);
                }
                if (byKey.size() == before) {
                    break; // página vazia ou repetida: fim dos resultados
                }
                if (page < pages) {
                    Thread.sleep(PAGE_DELAY_MS);
                }
            }
            List<ExternalJob> jobs = new ArrayList<>(byKey.values());
            log.info("Vagas.com: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CollectionResult.failure(source.getId(), startedAt, "VAGASCOM_ERROR", "Interrompido");
        } catch (Exception e) {
            log.error("Falha na coleta Vagas.com de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "VAGASCOM_ERROR", e.getMessage());
        }
    }

    /** URL da página N da busca (a primeira é o próprio endpoint). */
    static String pageUrl(String endpoint, int page) {
        if (page <= 1) {
            return endpoint;
        }
        return endpoint + (endpoint.contains("?") ? "&" : "?") + "pagina=" + page;
    }

    private static int resolvePages(String configuration) {
        if (configuration != null) {
            var matcher = PAGES.matcher(configuration);
            if (matcher.find()) {
                return Math.max(1, Math.min(MAX_PAGES, Integer.parseInt(matcher.group(1))));
            }
        }
        return DEFAULT_PAGES;
    }

    /** Vagas de uma página de resultados. */
    static List<ExternalJob> parse(String html) {
        Document doc = Jsoup.parse(html);
        List<ExternalJob> jobs = new ArrayList<>();
        for (Element card : doc.select("li.vaga")) {
            Element linkEl = card.selectFirst("a.link-detalhes-vaga");
            Element companyEl = card.selectFirst(".emprVaga");
            Element locationEl = card.selectFirst(".vaga-local");
            Element descEl = card.selectFirst(".detalhes p");

            if (linkEl == null) {
                continue;
            }
            String title = linkEl.attr("title");
            if (title == null || title.isBlank()) {
                title = linkEl.text();
            }
            String href = linkEl.attr("href");
            String applyUrl = href.startsWith("http") ? href : BASE_URL + href;
            String companyName = companyEl != null ? companyEl.text().trim() : null;
            String location = locationEl != null ? locationEl.text().trim() : null;
            String description = descEl != null ? descEl.text().trim() : null;
            String externalId = extractId(href);

            jobs.add(new ExternalJob(externalId, title.trim(), description, location,
                    applyUrl, applyUrl, null, companyName));
        }
        return jobs;
    }

    /** Extrai o identificador do path, ex.: /vagas/v2559xxx/desenvolvedor-junior */
    private static String extractId(String href) {
        if (href == null) return null;
        String[] parts = href.split("/");
        for (String part : parts) {
            if (part.startsWith("v") && part.length() > 3 && part.substring(1, 4).matches("\\d+")) {
                return "vagas-" + part;
            }
        }
        return null;
    }
}

