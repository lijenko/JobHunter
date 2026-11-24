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

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coletor da busca pública da Gupy (agregador: cada vaga pertence a uma empresa diferente).
 *
 * <p>A antiga API JSON ({@code employability-portal.gupy.io/api/v1/jobs}, {@code portal.api.gupy.io/api/job})
 * passou a responder 404. A página pública de busca {@code https://portal.gupy.io/job-search/term={termo}}
 * (robots.txt permite) é renderizada no servidor e traz os mesmos dados em {@code __NEXT_DATA__}
 * ({@code props.pageProps.initialJobList}), 12 vagas por página ({@code &page=N}).</p>
 *
 * <p>Endpoints antigos cadastrados nas fontes são convertidos automaticamente para a página de busca
 * (parâmetro {@code jobName}, {@code name} ou {@code term}). Respostas JSON no formato antigo continuam
 * aceitas. Quantidade de páginas: {@code pages=N} na configuração da fonte (padrão 10 = 120 vagas, máximo 20);
 * a coleta para antes quando a busca não tem mais resultados, então só as buscas grandes usam todas.</p>
 */
@Component
public class GupyCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(GupyCollector.class);

    static final String PORTAL_SEARCH = "https://portal.gupy.io/job-search/term=";
    private static final int DEFAULT_PAGES = 10;
    private static final int MAX_PAGES = 20;
    private static final long PAGE_DELAY_MS = 1000;
    private static final Pattern NEXT_DATA = Pattern.compile(
            "<script id=\"__NEXT_DATA__\" type=\"application/json\"[^>]*>(.*?)</script>", Pattern.DOTALL);
    private static final Pattern PAGES = Pattern.compile("pages\\s*=\\s*(\\d+)");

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
            String searchUrl = toPortalUrl(source.getEndpointUrl());
            int pages = resolvePages(source.getConfiguration());
            Map<String, ExternalJob> byKey = new LinkedHashMap<>();

            for (int page = 1; page <= pages; page++) {
                String url = page == 1 ? searchUrl : searchUrl + "&page=" + page;
                Page result;
                try {
                    result = parse(httpClient.get(url, true), objectMapper);
                } catch (com.jobhunter.shared.http.RateLimitedException e) {
                    if (byKey.isEmpty()) {
                        return CollectionResult.failure(source.getId(), startedAt, CollectionResult.RATE_LIMITED, e.getMessage());
                    }
                    log.info("Gupy: limite de requisições na página {} de '{}'; seguindo com {} vagas",
                            page, source.getName(), byKey.size());
                    break;
                } catch (IOException e) {
                    if (byKey.isEmpty()) {
                        throw e;
                    }
                    // Página posterior indisponível: fica com o que já foi coletado
                    log.warn("Gupy: página {} de '{}' falhou ({}); seguindo com {} vagas",
                            page, source.getName(), e.getMessage(), byKey.size());
                    break;
                }
                result.jobs().forEach(j -> byKey.putIfAbsent(j.externalId() != null ? j.externalId() : j.applyUrl(), j));
                if (result.jobs().isEmpty() || !result.hasMore()) {
                    break;
                }
                if (page < pages) {
                    Thread.sleep(PAGE_DELAY_MS);
                }
            }

            List<ExternalJob> jobs = new ArrayList<>(byKey.values());
            log.info("Gupy: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CollectionResult.failure(source.getId(), startedAt, "GUPY_ERROR", "Interrompido");
        } catch (Exception e) {
            log.error("Falha na coleta Gupy de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "GUPY_ERROR", e.getMessage());
        }
    }

    record Page(List<ExternalJob> jobs, boolean hasMore) {
    }

    /** Converte endpoints da antiga API JSON para a página pública de busca; outros URLs passam direto. */
    static String toPortalUrl(String endpoint) {
        URI uri = URI.create(endpoint);
        String host = uri.getHost() == null ? "" : uri.getHost();
        if (host.equals("portal.gupy.io")) {
            return endpoint;
        }
        if (host.equals("employability-portal.gupy.io") || host.equals("portal.api.gupy.io")) {
            String term = queryParam(uri.getRawQuery(), "jobName", "name", "term");
            if (term == null || term.isBlank()) {
                throw new IllegalArgumentException("Endpoint Gupy sem termo de busca: " + endpoint);
            }
            return PORTAL_SEARCH + URLEncoder.encode(term, StandardCharsets.UTF_8).replace("+", "%20");
        }
        return endpoint;
    }

    /** Lê a lista de vagas da página (__NEXT_DATA__) ou de uma resposta JSON no formato antigo. */
    static Page parse(String body, ObjectMapper objectMapper) throws IOException {
        JsonNode list;
        String trimmed = body.stripLeading();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            list = objectMapper.readTree(trimmed);
        } else {
            Matcher m = NEXT_DATA.matcher(body);
            if (!m.find()) {
                throw new IOException("Página da Gupy sem __NEXT_DATA__ (layout alterado?)");
            }
            list = objectMapper.readTree(m.group(1)).path("props").path("pageProps").path("initialJobList");
            if (list.isMissingNode()) {
                throw new IOException("Página da Gupy sem initialJobList (layout alterado?)");
            }
        }
        JsonNode data = list.has("data") ? list.path("data") : list;

        List<ExternalJob> jobs = new ArrayList<>();
        for (JsonNode node : data) {
            String externalId = firstText(node, "id");
            String title = firstText(node, "name", "title", "jobName");
            String companyName = firstText(node, "careerPageName", "companyName", "company");
            String applyUrl = firstText(node, "jobUrl", "url", "link");
            if (title == null || applyUrl == null) {
                continue;
            }
            String location = buildLocation(firstText(node, "city"), firstText(node, "state"),
                    firstText(node, "workplaceType"), node.path("isRemoteWork").asBoolean(false));
            jobs.add(new ExternalJob(externalId, title.trim(), firstText(node, "description"), location,
                    applyUrl, applyUrl, parseDate(firstText(node, "publishedDate", "publishedAt")), companyName));
        }

        JsonNode pagination = list.path("pagination");
        boolean hasMore = pagination.isMissingNode()
                || pagination.path("offset").asInt(0) + pagination.path("limit").asInt(jobs.size())
                < pagination.path("total").asInt(0);
        return new Page(jobs, hasMore);
    }

    private int resolvePages(String configuration) {
        if (configuration != null) {
            Matcher m = PAGES.matcher(configuration);
            if (m.find()) {
                return Math.max(1, Math.min(MAX_PAGES, Integer.parseInt(m.group(1))));
            }
        }
        return DEFAULT_PAGES;
    }

    private static String queryParam(String rawQuery, String... names) {
        if (rawQuery == null) return null;
        for (String name : names) {
            for (String pair : rawQuery.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && pair.substring(0, eq).equals(name)) {
                    return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                }
            }
        }
        return null;
    }

    static String buildLocation(String city, String state, String workplaceType, boolean remoteFlag) {
        StringBuilder sb = new StringBuilder();
        if (city != null && !city.isBlank()) sb.append(city);
        if (state != null && !state.isBlank() && !state.equals(city)) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(state);
        }
        String mode = remoteFlag || "remote".equalsIgnoreCase(workplaceType) ? "Remoto"
                : "hybrid".equalsIgnoreCase(workplaceType) ? "Híbrido"
                : "on-site".equalsIgnoreCase(workplaceType) ? "Presencial" : null;
        if (mode != null) {
            if (!sb.isEmpty()) sb.append(" — ");
            sb.append(mode);
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (!value.isMissingNode() && !value.isNull()) {
                String text = value.asText(null);
                if (text != null && !text.isBlank()) return text;
            }
        }
        return null;
    }

    private static Instant parseDate(String value) {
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