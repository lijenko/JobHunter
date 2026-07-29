package com.jobhunter.collection.infrastructure.collector.gupy;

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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para a API pública de busca da Gupy (portal de vagas).
 * Endpoint esperado:
 * https://portal.api.gupy.io/api/job?name={termo}&offset=0&limit=100
 * Cada resultado pertence a uma empresa diferente (agregador).
 */
@Component
public class GupyCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(GupyCollector.class);

    private final SafeHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public GupyCollector(SafeHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.GUPY;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            String body = httpClient.get(source.getEndpointUrl());
            JsonNode root = objectMapper.readTree(body);
            JsonNode data = root.has("data") ? root.path("data") : root;

            List<ExternalJob> jobs = new ArrayList<>();
            for (JsonNode node : data) {
                String externalId = firstText(node, "id");
                String title = firstText(node, "name", "title", "jobName");
                String companyName = firstText(node, "careerPageName", "companyName", "company");
                String applyUrl = firstText(node, "jobUrl", "url", "link");
                String description = firstText(node, "description");
                String city = firstText(node, "city");
                String state = firstText(node, "state");
                boolean remote = node.path("isRemoteWork").asBoolean(false);

                String location = buildLocation(city, state, remote);
                Instant publishedAt = parseDate(firstText(node, "publishedDate", "publishedAt"));

                if (title == null || applyUrl == null) {
                    continue;
                }
                jobs.add(new ExternalJob(externalId, title, description, location,
                        applyUrl, applyUrl, publishedAt, companyName));
            }
            log.info("Gupy: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Gupy de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "GUPY_ERROR", e.getMessage());
        }
    }

    private String buildLocation(String city, String state, boolean remote) {
        StringBuilder sb = new StringBuilder();
        if (city != null && !city.isBlank()) sb.append(city);
        if (state != null && !state.isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(state);
        }
        if (remote) {
            if (!sb.isEmpty()) sb.append(" — ");
            sb.append("Remoto");
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (!value.isMissingNode() && !value.isNull()) {
                String text = value.asText(null);
                if (text != null && !text.isBlank()) return text;
            }
        }
        return null;
    }

    private Instant parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(value).atZone(ZoneId.of("America/Sao_Paulo")).toInstant();
        } catch (Exception ignored) {
        }
        return null;
    }
}

