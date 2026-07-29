package com.jobhunter.collection.infrastructure.collector.greenhouse;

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

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para boards públicos do Greenhouse.
 * Endpoint esperado: https://boards-api.greenhouse.io/v1/boards/{token}/jobs?content=true
 */
@Component
public class GreenhouseCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(GreenhouseCollector.class);

    private final SafeHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public GreenhouseCollector(SafeHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.GREENHOUSE;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            String body = httpClient.get(source.getEndpointUrl());
            JsonNode root = objectMapper.readTree(body);
            JsonNode jobsNode = root.path("jobs");

            List<ExternalJob> jobs = new ArrayList<>();
            for (JsonNode jobNode : jobsNode) {
                String externalId = jobNode.path("id").asText(null);
                String title = jobNode.path("title").asText(null);
                String applyUrl = jobNode.path("absolute_url").asText(null);
                String location = jobNode.path("location").path("name").asText(null);
                String content = jobNode.path("content").asText(null);
                String description = content != null ? Jsoup.parse(content).text() : null;

                Instant publishedAt = parseDate(jobNode.path("updated_at").asText(null));

                if (title == null || applyUrl == null) {
                    continue;
                }
                jobs.add(new ExternalJob(externalId, title, description, location, applyUrl, applyUrl, publishedAt));
            }
            log.info("Greenhouse: {} vagas coletadas de {}", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Greenhouse de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "GREENHOUSE_ERROR", e.getMessage());
        }
    }

    private Instant parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (Exception e) {
            return null;
        }
    }
}

