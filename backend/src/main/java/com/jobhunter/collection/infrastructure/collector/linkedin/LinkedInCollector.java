package com.jobhunter.collection.infrastructure.collector.linkedin;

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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para a busca pública de vagas do LinkedIn (endpoint guest, sem login).
 * Endpoint esperado:
 * https://www.linkedin.com/jobs-guest/jobs/api/seeMoreJobPostings/search?keywords={termo}&location=Brazil&f_TPR=r604800
 * O parâmetro f_TPR=r604800 filtra vagas publicadas nos últimos 7 dias.
 *
 * Observação: coleta conservadora (1 página, intervalo longo) para respeitar limites da plataforma.
 */
@Component
public class LinkedInCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(LinkedInCollector.class);

    private final SafeHttpClient httpClient;

    public LinkedInCollector(SafeHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.LINKEDIN;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            String html = httpClient.get(source.getEndpointUrl(), true);
            Document doc = Jsoup.parse(html);

            List<ExternalJob> jobs = new ArrayList<>();
            for (Element card : doc.select("li")) {
                Element titleEl = card.selectFirst("h3.base-search-card__title");
                Element companyEl = card.selectFirst("h4.base-search-card__subtitle");
                Element locationEl = card.selectFirst("span.job-search-card__location");
                Element linkEl = card.selectFirst("a.base-card__full-link");
                Element timeEl = card.selectFirst("time");

                if (titleEl == null || linkEl == null) {
                    continue;
                }
                String title = titleEl.text().trim();
                String companyName = companyEl != null ? companyEl.text().trim() : null;
                String location = locationEl != null ? locationEl.text().trim() : null;
                String applyUrl = cleanUrl(linkEl.attr("href"));
                String externalId = extractId(card, applyUrl);
                Instant publishedAt = parseDate(timeEl != null ? timeEl.attr("datetime") : null);

                jobs.add(new ExternalJob(externalId, title, null, location,
                        applyUrl, applyUrl, publishedAt, companyName));
            }
            log.info("LinkedIn: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta LinkedIn de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "LINKEDIN_ERROR", e.getMessage());
        }
    }

    private String cleanUrl(String url) {
        if (url == null) return null;
        int queryIndex = url.indexOf('?');
        return queryIndex > 0 ? url.substring(0, queryIndex) : url;
    }

    /** Extrai o id da vaga do atributo data-entity-urn ou da URL. */
    private String extractId(Element card, String url) {
        Element urnEl = card.selectFirst("[data-entity-urn]");
        if (urnEl != null) {
            String urn = urnEl.attr("data-entity-urn");
            int idx = urn.lastIndexOf(':');
            if (idx > 0) return "li-" + urn.substring(idx + 1);
        }
        if (url != null) {
            String[] parts = url.split("-");
            String last = parts[parts.length - 1];
            if (last.matches("\\d+")) return "li-" + last;
        }
        return null;
    }

    private Instant parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value).atStartOfDay().toInstant(ZoneOffset.UTC);
        } catch (Exception e) {
            return null;
        }
    }
}

