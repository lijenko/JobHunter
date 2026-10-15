package com.jobhunter.collection.infrastructure.collector.workday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.collection.application.JobCollector;
import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.shared.http.SafeHttpClient;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Coletor para Workday (usado por Santander, Itaú e outros bancos).
 * Endpoint esperado (API cxs consumida pelo próprio site de carreiras):
 * https://{tenant}.wd{n}.myworkdayjobs.com/wday/cxs/{tenant}/{site}/jobs
 * O campo configuration da fonte define o searchText da busca.
 */
@Component
public class WorkdayCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(WorkdayCollector.class);

    private final SafeHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public WorkdayCollector(SafeHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.WORKDAY;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            String searchText = source.getConfiguration() != null ? source.getConfiguration() : "";
            String body = objectMapper.writeValueAsString(Map.of(
                    "appliedFacets", Map.of(),
                    "limit", 20,
                    "offset", 0,
                    "searchText", searchText
            ));
            String response = httpClient.postJson(source.getEndpointUrl(), body);
            JsonNode root = objectMapper.readTree(response);
            JsonNode postings = root.path("jobPostings");

            String publicBase = derivePublicBase(source.getEndpointUrl());
            String cxsBase = source.getEndpointUrl().replaceAll("/jobs$", "");

            List<ExternalJob> jobs = new ArrayList<>();
            for (JsonNode node : postings) {
                String title = node.path("title").asText(null);
                String externalPath = node.path("externalPath").asText(null);
                String location = node.path("locationsText").asText(null);
                String externalId = node.path("bulletFields").isArray() && node.path("bulletFields").size() > 0
                        ? node.path("bulletFields").get(0).asText(null)
                        : null;
                Instant publishedAt = parsePostedOn(node.path("postedOn").asText(null));

                if (title == null || externalPath == null) {
                    continue;
                }
                String applyUrl = publicBase + externalPath;
                String description = fetchDescription(cxsBase, externalPath);
                jobs.add(new ExternalJob(externalId, title, description, location, applyUrl, applyUrl, publishedAt, null));
            }
            log.info("Workday: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Workday de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "WORKDAY_ERROR", e.getMessage());
        }
    }

    /**
     * Busca o detalhe da vaga (GET no cxs) para obter a descrição —
     * essencial para o score identificar se é vaga de tecnologia.
     * Falhas são toleradas (vaga fica sem descrição).
     */
    private String fetchDescription(String cxsBase, String externalPath) {
        try {
            String detailUrl = cxsBase + externalPath;
            String body = httpClient.get(detailUrl, true);
            JsonNode root = objectMapper.readTree(body);
            String html = root.path("jobPostingInfo").path("jobDescription").asText(null);
            if (html == null || html.isBlank()) return null;
            String text = org.jsoup.Jsoup.parse(html).text();
            return text.isBlank() ? null : text;
        } catch (Exception e) {
            log.debug("Sem descrição Workday para {}: {}", externalPath, e.getMessage());
            return null;
        }
    }

    /**
     * Converte "Posted Today" / "Posted Yesterday" / "Posted 3 Days Ago" /
     * "Posted 30+ Days Ago" em data aproximada. Vagas "30+" viram 31 dias
     * (e são bloqueadas pela regra de notificação de 7 dias).
     */
    private Instant parsePostedOn(String postedOn) {
        if (postedOn == null || postedOn.isBlank()) return null;
        String lower = postedOn.toLowerCase();
        if (lower.contains("today") || lower.contains("hoje")) {
            return Instant.now();
        }
        if (lower.contains("yesterday") || lower.contains("ontem")) {
            return Instant.now().minus(java.time.Duration.ofDays(1));
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)(\\+)?\\s*(days?|dias?)").matcher(lower);
        if (m.find()) {
            long days = Long.parseLong(m.group(1));
            if (m.group(2) != null) days++; // "30+" → 31
            return Instant.now().minus(java.time.Duration.ofDays(days));
        }
        return null;
    }

    /**
     * Converte a URL da API cxs para a base pública do site de vagas:
     * https://host/wday/cxs/{tenant}/{site}/jobs → https://host/{site}
     */
    private String derivePublicBase(String cxsUrl) {
        URI uri = URI.create(cxsUrl);
        String[] segments = uri.getPath().split("/");
        // /wday/cxs/{tenant}/{site}/jobs → segments: ["", "wday", "cxs", tenant, site, "jobs"]
        String site = segments.length >= 5 ? segments[4] : "";
        return uri.getScheme() + "://" + uri.getHost() + "/" + site;
    }
}

