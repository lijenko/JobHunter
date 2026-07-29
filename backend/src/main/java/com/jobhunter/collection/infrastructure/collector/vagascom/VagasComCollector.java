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
 */
@Component
public class VagasComCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(VagasComCollector.class);
    private static final String BASE_URL = "https://www.vagas.com.br";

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
            String html = httpClient.get(source.getEndpointUrl(), true);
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
            log.info("Vagas.com: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Vagas.com de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "VAGASCOM_ERROR", e.getMessage());
        }
    }

    /** Extrai o identificador do path, ex.: /vagas/v2559xxx/desenvolvedor-junior */
    private String extractId(String href) {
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

