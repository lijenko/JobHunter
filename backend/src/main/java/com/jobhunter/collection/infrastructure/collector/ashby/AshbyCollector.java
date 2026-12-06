package com.jobhunter.collection.infrastructure.collector.ashby;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.application.JobCollector;
import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.shared.http.SafeHttpClient;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para quadros públicos do Ashby (usado pelo Nubank).
 * Endpoint esperado: https://api.ashbyhq.com/posting-api/job-board/{empresa}
 *
 * <p>A API devolve o quadro COMPLETO da empresa em uma resposta ({@code jobs[]}), com a descrição de cada
 * vaga. Vagas não listadas ({@code isListed=false}) são ignoradas.</p>
 */
@Component
public class AshbyCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(AshbyCollector.class);

    private final SafeHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public AshbyCollector(SafeHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.ASHBY;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            List<ExternalJob> jobs = parse(httpClient.get(source.getEndpointUrl()), objectMapper);
            log.info("Ashby: {} vagas coletadas de {}", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Ashby de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "ASHBY_ERROR", e.getMessage());
        }
    }

    /** Vagas listadas do quadro. */
    static List<ExternalJob> parse(String body, ObjectMapper objectMapper) throws IOException {
        JsonNode jobsNode = objectMapper.readTree(body).path("jobs");
        if (!jobsNode.isArray()) {
            throw new IOException("Resposta do Ashby sem a lista de vagas (formato alterado?)");
        }
        List<ExternalJob> jobs = new ArrayList<>();
        for (JsonNode node : jobsNode) {
            if (!node.path("isListed").asBoolean(true)) {
                continue;
            }
            String externalId = text(node, "id");
            String title = text(node, "title");
            String jobUrl = text(node, "jobUrl");
            String applyUrl = text(node, "applyUrl");
            if (title == null || (jobUrl == null && applyUrl == null)) {
                continue;
            }
            String description = text(node, "descriptionPlain");
            if (description == null) {
                String html = text(node, "descriptionHtml");
                description = html != null ? Jsoup.parse(html).text() : null;
            }
            jobs.add(new ExternalJob(externalId, title.trim(), description, location(node),
                    applyUrl != null ? applyUrl : jobUrl, jobUrl != null ? jobUrl : applyUrl,
                    parseDate(text(node, "publishedAt"))));
        }
        return jobs;
    }

    /**
     * "São Paulo, Brazil — Híbrido": a cidade vem em {@code location}, o país em {@code address.postalAddress}
     * (sem ele, "Miami" ou "Palo Alto" não seriam reconhecidas como exterior pelos filtros) e o modelo de
     * trabalho em {@code workplaceType}/{@code isRemote}.
     */
    private static String location(JsonNode node) {
        String location = text(node, "location");
        String country = text(node.path("address").path("postalAddress"), "addressCountry");
        if (location != null && country != null
                && !location.toLowerCase(java.util.Locale.ROOT).contains(country.toLowerCase(java.util.Locale.ROOT))) {
            location = location + ", " + country;
        }
        String workplace = text(node, "workplaceType");
        String mode = "Remote".equalsIgnoreCase(workplace) || (workplace == null && node.path("isRemote").asBoolean(false))
                ? "Remoto"
                : "Hybrid".equalsIgnoreCase(workplace) ? "Híbrido"
                : "OnSite".equalsIgnoreCase(workplace) ? "Presencial" : null;
        if (location == null) {
            return mode;
        }
        return mode == null ? location : location + " \u2014 " + mode;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText(null);
        return text == null || text.isBlank() ? null : text;
    }

    private static Instant parseDate(String value) {
        if (value == null) return null;
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (Exception e) {
            return null;
        }
    }
}


