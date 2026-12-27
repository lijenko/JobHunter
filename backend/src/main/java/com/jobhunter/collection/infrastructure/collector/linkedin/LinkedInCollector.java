package com.jobhunter.collection.infrastructure.collector.linkedin;

import com.jobhunter.collection.application.JobCollector;
import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.collection.domain.ExternalJob;
import com.jobhunter.shared.http.RateLimitedException;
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
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Component
public class LinkedInCollector implements JobCollector {
    private static final Logger log = LoggerFactory.getLogger(LinkedInCollector.class);

    private static final int DEFAULT_PAGES = 5;
    private static final int MAX_PAGES = 10;
    private static final int PAGE_SIZE = 10;
    private static final int MAX_DESCRIPTION_FETCHES = 12;
    private static final long PAGE_DELAY_MS = 800;
    private static final long DETAIL_DELAY_MS = 350;
    private static final int ENRICHED_CACHE_SIZE = 5000;
    static final long RECENT_WINDOW_SECONDS = 86_400;
    static final int RECENT_SWEEPS_PER_FULL = 3;
    private static final ZoneId PUBLICATION_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Pattern WINDOW = Pattern.compile("([?&]f_TPR=r)(\\d+)");

    private static final class Sweep {
        boolean capped;
        int recentRuns;
    }

    private final Map<UUID, Sweep> sweeps = new ConcurrentHashMap<>();

    private static final String JOB_POSTING_URL =
            "https://www.linkedin.com/jobs-guest/jobs/api/jobPosting/";

    private static final String RATE_LIMITED = CollectionResult.RATE_LIMITED;

    private final Map<String, Boolean> enrichedIds = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > ENRICHED_CACHE_SIZE;
                }
            });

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
            int pages = resolvePages(source.getConfiguration());
            Sweep sweep = sweeps.computeIfAbsent(source.getId(), id -> new Sweep());
            boolean recent;
            synchronized (sweep) {
                recent = sweep.capped && sweep.recentRuns < RECENT_SWEEPS_PER_FULL
                        && windowSeconds(source.getEndpointUrl()) > RECENT_WINDOW_SECONDS;
            }
            String searchUrl = recent ? withWindow(source.getEndpointUrl(), RECENT_WINDOW_SECONDS) : source.getEndpointUrl();
            Map<String, ExternalJob> byKey = new LinkedHashMap<>();

            for (int page = 0; page < pages; page++) {
                String pageUrl = withStart(searchUrl, page * PAGE_SIZE);
                String html;
                try {
                    html = httpClient.get(pageUrl, true);
                } catch (RateLimitedException e) {
                    if (byKey.isEmpty()) {
                        return CollectionResult.failure(source.getId(), startedAt, RATE_LIMITED, e.getMessage());
                    }
                    log.info("LinkedIn: limite de requisições na página {} de '{}'; seguindo com {} vagas",
                            page, source.getName(), byKey.size());
                    break;
                } catch (Exception e) {
                    if (byKey.isEmpty()) {
                        throw e;
                    }
                    log.warn("LinkedIn: página {} de '{}' falhou: {}", page, source.getName(), e.getMessage());
                    break;
                }
                List<ExternalJob> pageJobs = parseCards(html);
                if (pageJobs.isEmpty()) {
                    break;
                }
                int before = byKey.size();
                for (ExternalJob job : pageJobs) {
                    byKey.putIfAbsent(keyOf(job), job);
                }
                if (byKey.size() == before) {
                    break;
                }
                if (page < pages - 1) {
                    Thread.sleep(PAGE_DELAY_MS);
                }
            }

            synchronized (sweep) {
                if (recent) {
                    sweep.recentRuns++;
                } else {
                    sweep.capped = byKey.size() >= pages * PAGE_SIZE;
                    sweep.recentRuns = 0;
                }
            }

            List<ExternalJob> jobs = enrichDescriptions(new ArrayList<>(byKey.values()));
            log.info("LinkedIn: {} vagas coletadas de '{}' (até {} páginas, {})", jobs.size(), source.getName(), pages,
                    recent ? "janela das últimas 24 h" : "janela completa");
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta LinkedIn de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "LINKEDIN_ERROR", e.getMessage());
        }
    }

    private List<ExternalJob> parseCards(String html) {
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
        return jobs;
    }

    private List<ExternalJob> enrichDescriptions(List<ExternalJob> jobs) {
        List<ExternalJob> enriched = new ArrayList<>(jobs.size());
        int fetched = 0;
        boolean rateLimited = false;
        for (ExternalJob job : jobs) {
            String jobId = numericId(job.externalId());
            if (rateLimited || jobId == null || enrichedIds.containsKey(jobId) || fetched >= MAX_DESCRIPTION_FETCHES) {
                enriched.add(job);
                continue;
            }
            String description;
            try {
                description = fetchDescription(jobId);
            } catch (RateLimitedException e) {
                log.info("LinkedIn: limite de requisições ao buscar descrições; restantes ficam para a próxima coleta");
                rateLimited = true;
                enriched.add(job);
                continue;
            }
            fetched++;
            enrichedIds.put(jobId, Boolean.TRUE);
            enriched.add(description == null ? job : new ExternalJob(
                    job.externalId(), job.title(), description, job.location(),
                    job.applyUrl(), job.sourceUrl(), job.publishedAt(), job.companyName()));
            try {
                Thread.sleep(DETAIL_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return enriched;
    }

    private String fetchDescription(String jobId) throws RateLimitedException {
        try {
            Document doc = Jsoup.parse(httpClient.get(JOB_POSTING_URL + jobId, true));
            Element body = doc.selectFirst("div.show-more-less-html__markup");
            if (body == null) {
                body = doc.selectFirst("div.description__text");
            }
            StringBuilder text = new StringBuilder();
            if (body != null) {
                text.append(body.text());
            }
            for (Element criteria : doc.select("li.description__job-criteria-item")) {
                text.append(' ').append(criteria.text());
            }
            String result = text.toString().trim();
            return result.isBlank() ? null : result;
        } catch (RateLimitedException e) {
            throw e;
        } catch (Exception e) {
            log.debug("LinkedIn: descrição indisponível para {}: {}", jobId, e.getMessage());
            return null;
        }
    }

    private int resolvePages(String configuration) {
        if (configuration == null || configuration.isBlank()) {
            return DEFAULT_PAGES;
        }
        var matcher = Pattern.compile("pages\\s*=\\s*(\\d+)").matcher(configuration);
        if (matcher.find()) {
            return Math.max(1, Math.min(MAX_PAGES, Integer.parseInt(matcher.group(1))));
        }
        return DEFAULT_PAGES;
    }

    private String withStart(String url, int start) {
        if (url.matches("(?s).*[?&]start=\\d+.*")) {
            return url.replaceAll("([?&]start=)\\d+", "$1" + start);
        }
        return url + (url.contains("?") ? "&" : "?") + "start=" + start;
    }

    private String keyOf(ExternalJob job) {
        return job.externalId() != null ? job.externalId() : job.applyUrl();
    }

    private String cleanUrl(String url) {
        if (url == null) return null;
        int queryIndex = url.indexOf('?');
        return queryIndex > 0 ? url.substring(0, queryIndex) : url;
    }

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

    private String numericId(String externalId) {
        if (externalId == null) return null;
        String digits = externalId.replaceAll("\\D", "");
        return digits.isBlank() ? null : digits;
    }

    static long windowSeconds(String url) {
        var matcher = WINDOW.matcher(url);
        return matcher.find() ? Long.parseLong(matcher.group(2)) : 0;
    }

    static String withWindow(String url, long seconds) {
        return WINDOW.matcher(url).replaceAll("$1" + seconds);
    }

    static Instant parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value).atStartOfDay(PUBLICATION_ZONE).toInstant();
        } catch (Exception e) {
            return null;
        }
    }
}

