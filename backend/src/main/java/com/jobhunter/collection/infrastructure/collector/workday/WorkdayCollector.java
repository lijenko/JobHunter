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
 *
 * <p>A busca é paginada ({@value #PAGE_SIZE} por página, até {@value #MAX_PAGES} páginas): antes só as 20
 * primeiras vagas eram lidas. A descrição de cada vaga (uma requisição por vaga) fica em cache por 24 h,
 * para que mais páginas não multipliquem as requisições a cada coleta.</p>
 */
@Component
public class WorkdayCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(WorkdayCollector.class);

    static final int PAGE_SIZE = 20;
    /** 15 páginas = 300 vagas: a busca "tecnologia" do Santander tinha 284 em 24/11/2026. */
    static final int MAX_PAGES = 15;
    private static final java.time.Duration DETAIL_TTL = java.time.Duration.ofHours(24);
    private static final int DETAIL_CACHE_SIZE = 1000;
    private static final long DETAIL_DELAY_MS = 150;

    private record CachedDetail(String description, String location, Instant fetchedAt) {
    }

    /** O que o detalhe da vaga informa: descrição e local (qualquer um pode faltar). */
    record Detail(String description, String location) {
    }

    /** Detalhes já lidos (por URL de detalhe), relidos depois de {@link #DETAIL_TTL}. */
    private final Map<String, CachedDetail> details = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedDetail> eldest) {
                    return size() > DETAIL_CACHE_SIZE;
                }
            });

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
            String publicBase = derivePublicBase(source.getEndpointUrl());
            String cxsBase = source.getEndpointUrl().replaceAll("/jobs$", "");

            // Por caminho da vaga: a mesma vaga pode reaparecer entre páginas se o quadro mudar durante a coleta
            Map<String, ExternalJob> byPath = new java.util.LinkedHashMap<>();
            int total = -1;
            for (int page = 0; page < MAX_PAGES; page++) {
                int offset = page * PAGE_SIZE;
                String body = objectMapper.writeValueAsString(Map.of(
                        "appliedFacets", Map.of(),
                        "limit", PAGE_SIZE,
                        "offset", offset,
                        "searchText", searchText
                ));
                JsonNode root;
                try {
                    root = objectMapper.readTree(httpClient.postJson(source.getEndpointUrl(), body));
                } catch (java.io.IOException e) {
                    if (page == 0) {
                        throw e;
                    }
                    // Página posterior indisponível: fica com o que já foi coletado
                    log.warn("Workday: página {} de '{}' falhou ({}); seguindo com {} vagas",
                            page + 1, source.getName(), e.getMessage(), byPath.size());
                    break;
                }
                if (page == 0) {
                    // O total só é confiável na primeira página (algumas instalações devolvem 0 nas seguintes)
                    total = root.path("total").asInt(-1);
                }
                JsonNode postings = root.path("jobPostings");
                int received = 0;
                int before = byPath.size();
                for (JsonNode node : postings) {
                    received++;
                    String title = node.path("title").asText(null);
                    String externalPath = node.path("externalPath").asText(null);
                    if (title == null || externalPath == null || byPath.containsKey(externalPath)) {
                        continue;
                    }
                    String location = node.path("locationsText").asText(null);
                    String externalId = node.path("bulletFields").isArray() && node.path("bulletFields").size() > 0
                            ? node.path("bulletFields").get(0).asText(null)
                            : null;
                    Instant publishedAt = parsePostedOn(node.path("postedOn").asText(null));
                    String applyUrl = publicBase + externalPath;
                    Detail detail = detail(cxsBase, externalPath);
                    if (location == null || location.isBlank()) {
                        // Há instalações (Accenture) cuja listagem não traz locationsText: sem o local do detalhe a
                        // vaga entrava sem cidade nem país, e vagas no exterior não eram reconhecidas
                        location = detail.location();
                    }
                    byPath.put(externalPath, new ExternalJob(externalId, title, detail.description(), location,
                            applyUrl, applyUrl, publishedAt, null));
                }
                boolean lastPage = received < PAGE_SIZE || byPath.size() == before
                        || (total >= 0 && offset + PAGE_SIZE >= total);
                if (lastPage) {
                    break;
                }
            }

            List<ExternalJob> jobs = new ArrayList<>(byPath.values());
            log.info("Workday: {} vagas coletadas de '{}'{}", jobs.size(), source.getName(),
                    total > jobs.size() ? " (a busca tem " + total + ")" : "");
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta Workday de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "WORKDAY_ERROR", e.getMessage());
        }
    }

    /** Detalhe da vaga, do cache quando lido há menos de 24 h. Falhas não ficam em cache (nova tentativa na próxima coleta). */
    private Detail detail(String cxsBase, String externalPath) {
        String key = cxsBase + externalPath;
        CachedDetail cached = details.get(key);
        if (cached != null && cached.fetchedAt().isAfter(Instant.now().minus(DETAIL_TTL))) {
            return new Detail(cached.description(), cached.location());
        }
        Detail detail = fetchDetail(cxsBase, externalPath);
        if (detail.description() != null) {
            details.put(key, new CachedDetail(detail.description(), detail.location(), Instant.now()));
        }
        try {
            Thread.sleep(DETAIL_DELAY_MS); // até 300 vagas por coleta: não dispara tudo de uma vez
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return detail;
    }

    /**
     * Busca o detalhe da vaga (GET no cxs) para obter a descrição —
     * essencial para o score identificar se é vaga de tecnologia — e o local.
     * Falhas são toleradas (vaga fica sem descrição).
     */
    private Detail fetchDetail(String cxsBase, String externalPath) {
        try {
            String detailUrl = cxsBase + externalPath;
            String body = httpClient.get(detailUrl, true);
            return parseDetail(objectMapper.readTree(body));
        } catch (Exception e) {
            log.debug("Sem detalhe Workday para {}: {}", externalPath, e.getMessage());
            return new Detail(null, null);
        }
    }

    /** Descrição (HTML → texto) e local ("cidade, país") a partir da resposta de detalhe do cxs. */
    static Detail parseDetail(JsonNode root) {
        JsonNode info = root.path("jobPostingInfo");
        String description = null;
        String html = info.path("jobDescription").asText(null);
        if (html != null && !html.isBlank()) {
            String text = org.jsoup.Jsoup.parse(html).text();
            description = text.isBlank() ? null : text;
        }
        return new Detail(description, detailLocation(info));
    }

    /** "São Paulo - Sao Paulo, Brazil": o país entra no local para o filtro de vagas no exterior. */
    private static String detailLocation(JsonNode info) {
        String location = info.path("location").asText(null);
        String country = info.path("country").path("descriptor").asText(null);
        boolean hasLocation = location != null && !location.isBlank();
        boolean hasCountry = country != null && !country.isBlank();
        if (!hasLocation) {
            return hasCountry ? country.trim() : null;
        }
        if (!hasCountry || location.toLowerCase(java.util.Locale.ROOT).contains(country.toLowerCase(java.util.Locale.ROOT))) {
            return location.trim();
        }
        return location.trim() + ", " + country.trim();
    }

    /**
     * Converte "Posted Today" / "Posted Yesterday" / "Posted 3 Days Ago" /
     * "Posted 30+ Days Ago" em data aproximada. Vagas "30+" viram 31 dias
     * (e são bloqueadas pela regra de notificação de 14 dias).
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

