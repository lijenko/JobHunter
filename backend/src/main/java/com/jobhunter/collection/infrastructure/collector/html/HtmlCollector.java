package com.jobhunter.collection.infrastructure.collector.html;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Coletor HTML genérico (Jsoup) para sites sem API, como InfoJobs e oTrainee.
 *
 * <p>O campo {@code configuration} define o filtro de links, aceitando duas formas:</p>
 * <ul>
 *   <li>texto simples — o href precisa conter esse trecho (ex.: {@code /vaga-de-});</li>
 *   <li>{@code regex:<expressão>} — o href precisa casar com a expressão
 *       (ex.: {@code regex:otrainee\.com\.br/\d{4}/\d{2}/\d{2}/}), necessário para
 *       sites WordPress cujas URLs de vaga não contêm a palavra "vaga".</li>
 * </ul>
 *
 * <p>Opcionalmente aceita os parâmetros extras {@code |details} (busca a descrição
 * na página da vaga) e {@code |location=Brasil} (define a localização padrão,
 * usada pelas regras de notificação quando o site não informa a cidade).</p>
 */
@Component
public class HtmlCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(HtmlCollector.class);

    private static final int MAX_DETAIL_FETCHES = 20;
    private static final long DETAIL_DELAY_MS = 400;
    private static final int MAX_DESCRIPTION_CHARS = 20000;
    private static final int ENRICHED_CACHE_SIZE = 5000;

    /**
     * URLs cuja descrição já foi buscada — evita gastar a cota de enriquecimento
     * repetindo vagas antigas a cada ciclo, priorizando os posts novos.
     */
    private final Map<String, Boolean> enrichedUrls = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > ENRICHED_CACHE_SIZE;
                }
            });

    private final SafeHttpClient httpClient;

    public HtmlCollector(SafeHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.HTML;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            Config config = Config.parse(source.getConfiguration());
            String html = httpClient.get(source.getEndpointUrl(), true);
            Document doc = Jsoup.parse(html, source.getEndpointUrl());

            // Deduplica por URL dentro da própria página
            Map<String, ExternalJob> byUrl = new LinkedHashMap<>();
            for (Element link : doc.select("a[href]")) {
                String href = link.absUrl("href");
                if (href.isBlank() || !config.matches(href)) {
                    continue;
                }
                String title = firstNonBlank(link.attr("title"), link.text());
                if (title == null || title.length() < 8 || title.length() > 200) {
                    continue;
                }
                byUrl.putIfAbsent(href, new ExternalJob(null, title.trim(), null, config.defaultLocation(),
                        href, href, null, null));
            }

            List<ExternalJob> jobs = config.fetchDetails()
                    ? enrichDescriptions(new ArrayList<>(byUrl.values()))
                    : new ArrayList<>(byUrl.values());
            log.info("HTML: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta HTML de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "HTML_ERROR", e.getMessage());
        }
    }

    /**
     * Abre a página de cada vaga para capturar a descrição — sem ela o matching
     * não pontua tecnologias, salário nem detecta remoto/híbrido.
     */
    private List<ExternalJob> enrichDescriptions(List<ExternalJob> jobs) {
        List<ExternalJob> enriched = new ArrayList<>(jobs.size());
        int fetched = 0;
        for (ExternalJob job : jobs) {
            if (fetched >= MAX_DETAIL_FETCHES || enrichedUrls.containsKey(job.sourceUrl())) {
                enriched.add(job);
                continue;
            }
            String description = fetchDescription(job.sourceUrl());
            fetched++;
            enrichedUrls.put(job.sourceUrl(), Boolean.TRUE);
            enriched.add(description == null ? job : new ExternalJob(
                    job.externalId(), job.title(), description, job.location(),
                    job.applyUrl(), job.sourceUrl(), job.publishedAt(), job.companyName()));
            try {
                Thread.sleep(DETAIL_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return enriched;
    }

    private String fetchDescription(String url) {
        try {
            Document doc = Jsoup.parse(httpClient.get(url, true), url);
            Element content = firstNonNull(
                    doc.selectFirst("article"),
                    doc.selectFirst("div.entry-content"),
                    doc.selectFirst("main"),
                    doc.body());
            if (content == null) {
                return null;
            }
            content.select("script, style, nav, header, footer, aside").remove();
            String text = content.text().trim();
            if (text.isBlank()) {
                return null;
            }
            return text.length() > MAX_DESCRIPTION_CHARS ? text.substring(0, MAX_DESCRIPTION_CHARS) : text;
        } catch (Exception e) {
            log.debug("HTML: descrição indisponível em {}: {}", url, e.getMessage());
            return null;
        }
    }

    private Element firstNonNull(Element... elements) {
        for (Element element : elements) {
            if (element != null) return element;
        }
        return null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    /** Configuração da fonte: "filtro|details|location=Brasil" ou "regex:...|details". */
    private record Config(String contains, Pattern regex, boolean fetchDetails, String defaultLocation) {

        static Config parse(String configuration) {
            String contains = "vaga";
            Pattern regex = null;
            boolean details = false;
            String location = null;

            if (configuration != null && !configuration.isBlank()) {
                String[] parts = configuration.split("\\|");
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i].trim();
                    if (part.isEmpty()) {
                        continue;
                    }
                    if (part.equalsIgnoreCase("details")) {
                        details = true;
                    } else if (part.toLowerCase().startsWith("location=")) {
                        location = part.substring("location=".length()).trim();
                    } else if (part.toLowerCase().startsWith("regex:")) {
                        regex = Pattern.compile(part.substring("regex:".length()).trim());
                        contains = null;
                    } else if (i == 0) {
                        contains = part;
                    }
                }
            }
            return new Config(contains, regex, details, location);
        }

        boolean matches(String href) {
            return regex != null ? regex.matcher(href).find() : href.contains(contains);
        }
    }
}
