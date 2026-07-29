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

/**
 * Coletor HTML genérico (Jsoup) para sites sem API, como InfoJobs e oTrainee.
 * O campo configuration define o filtro de links: apenas anchors cujo href
 * contenha esse texto são considerados vagas (ex.: "/vaga-de-").
 */
@Component
public class HtmlCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(HtmlCollector.class);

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
            String linkFilter = source.getConfiguration() != null && !source.getConfiguration().isBlank()
                    ? source.getConfiguration()
                    : "vaga";
            String html = httpClient.get(source.getEndpointUrl(), true);
            Document doc = Jsoup.parse(html, source.getEndpointUrl());

            // Deduplica por URL dentro da própria página
            Map<String, ExternalJob> byUrl = new LinkedHashMap<>();
            for (Element link : doc.select("a[href]")) {
                String href = link.absUrl("href");
                if (href.isBlank() || !href.contains(linkFilter)) {
                    continue;
                }
                String title = firstNonBlank(link.attr("title"), link.text());
                if (title == null || title.length() < 8 || title.length() > 200) {
                    continue;
                }
                byUrl.putIfAbsent(href, new ExternalJob(null, title.trim(), null, null, href, href, null, null));
            }

            List<ExternalJob> jobs = new ArrayList<>(byUrl.values());
            log.info("HTML: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta HTML de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "HTML_ERROR", e.getMessage());
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }
}

