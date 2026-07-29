package com.jobhunter.collection.infrastructure.collector.lever;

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
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor para postings públicos do Lever.
 * Endpoint esperado: https://api.lever.co/v0/postings/{company}?mode=json
 */
@Component
public class LeverCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(LeverCollector.class);

    private final SafeHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public LeverCollector(SafeHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(JobSource source) {
        return source.getSourceType() == SourceType.LEVER;
    }

    @Override
    public CollectionResult collect(JobSource source) {
        Instant startedAt = Instant.now();
        try {
            String body = httpClient.get(source.getEndpointUrl());
            JsonNode root = objectMapper.readTree(body);

            List<ExternalJob> jobs = new ArrayList<>();
            for (JsonNode node : root) {
                String externalId = node.path("id").asText(null);
                String title = node.path("text").asText(null);
                String applyUrl = node.path("hostedUrl").asText(null);
                String location = node.path("categories").path("location").asText(null);
                String description = node.path("descriptionPlain").asText(null);
                long createdAt = node.path("createdAt").asLong(0);
                Instant publishedAt = createdAt > 0 ? Instant.ofEpochMilli(createdAt) : null;

                if (title == null || applyUrl == null) {
                    continue;
                }
                jobs.add(new ExternalJob(externalId, title, description, location, applyUrl, applyUrl, publishedAt));
            }
            log.info("Lever: {} vagas coletadas de {}", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Lever de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "LEVER_ERROR", e.getMessage());
        }
    }
}

