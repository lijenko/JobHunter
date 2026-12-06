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
import java.util.regex.Pattern;

/**
 * Coletor HTML genérico (Jsoup) para sites sem API, como InfoJobs e oTrainee.
 *
 * <p>O campo {@code configuration} define o filtro de links, aceitando duas formas:</p>
 * <ul>
 *   <li>texto simples — o href precisa conter esse trecho (ex.: {@code /vaga-de-});</li>
 *   <li>{@code regex:<expressão>} — o href precisa casar com a expressão
 *       (ex.: {@code regex:otrainee\.com\.br/\d{4}/\d{2}/\d{2}/}), necessário para
 *       sites WordPress cujas URLs de vaga não contêm a palavra "vaga".</li>
 * </ul>
 *
 * <p>Opcionalmente aceita os parâmetros extras {@code |details} (busca a descrição
 * na página da vaga), {@code |location=Brasil} (define a localização padrão,
 * usada pelas regras de notificação quando o site não informa a cidade) e
 * {@code |title=slug} (título a partir do link, ex.: {@code /trainee-sotreq-2027/} →
 * "Trainee Sotreq 2027").</p>
 *
 * <p><b>Título da vaga</b>: o {@code <h1>} da página da vaga, quando {@code details} está ligado; senão o
 * slug ({@code title=slug}), o atributo {@code title} do link, o cabeçalho dentro do link ou o texto do link.
 * O texto inteiro de um cartão não serve de título: no oTrainee ele junta empresa, cursos e a contagem
 * regressiva ("Fecha em 8 dias"), que muda todo dia e fazia a mesma vaga ser gravada de novo.</p>
 */
@Component
public class HtmlCollector implements JobCollector {

    private static final Logger log = LoggerFactory.getLogger(HtmlCollector.class);

    private static final int MAX_DETAIL_FETCHES = 20;
    private static final long DETAIL_DELAY_MS = 400;
    private static final int MAX_DESCRIPTION_CHARS = 20000;
    private static final int ENRICHED_CACHE_SIZE = 5000;
    private static final int MIN_TITLE_CHARS = 8;
    private static final int MAX_TITLE_CHARS = 200;
    private static final int MAX_PAGES = 10;
    private static final long PAGE_DELAY_MS = 800;

    /**
     * Páginas de vaga já lidas → título encontrado nelas ("" quando a página não tem). Evita gastar a cota de
     * enriquecimento repetindo vagas antigas a cada ciclo e mantém o MESMO título entre as coletas.
     */
    private final Map<String, String> detailTitles = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > ENRICHED_CACHE_SIZE;
                }
            });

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
            Config config = Config.parse(source.getConfiguration());

            // Deduplica por URL entre os links da página e entre as páginas da listagem
            Map<String, ExternalJob> byUrl = new LinkedHashMap<>();
            for (int page = 1; page <= config.pages(); page++) {
                String pageUrl = config.pageUrl(source.getEndpointUrl(), page);
                String html;
                try {
                    html = httpClient.get(pageUrl, true);
                } catch (java.io.IOException e) {
                    if (page == 1) {
                        throw e;
                    }
                    // Página posterior indisponível: fica com o que já foi coletado
                    log.warn("HTML: página {} de '{}' falhou ({}); seguindo com {} vagas",
                            page, source.getName(), e.getMessage(), byUrl.size());
                    break;
                }
                Document doc = Jsoup.parse(html, pageUrl);
                int before = byUrl.size();
                for (Element link : doc.select("a[href]")) {
                    String href = link.absUrl("href");
                    if (href.isBlank() || !config.matches(href)) {
                        continue;
                    }
                    String title = cardTitle(link, href, config);
                    if (!validTitle(title)) {
                        continue;
                    }
                    byUrl.putIfAbsent(href, new ExternalJob(null, title.trim(), null, config.defaultLocation(),
                            href, href, null, null));
                }
                if (byUrl.size() == before) {
                    break; // página sem links novos: fim da listagem
                }
                if (page < config.pages()) {
                    Thread.sleep(PAGE_DELAY_MS);
                }
            }

            List<ExternalJob> jobs = config.fetchDetails()
                    ? enrichDescriptions(new ArrayList<>(byUrl.values()))
                    : new ArrayList<>(byUrl.values());
            log.info("HTML: {} vagas coletadas de '{}'", jobs.size(), source.getName());
            return CollectionResult.success(source.getId(), startedAt, jobs);
        } catch (Exception e) {
            log.error("Falha na coleta HTML de {}: {}", source.getName(), e.getMessage());
            return CollectionResult.failure(source.getId(), startedAt, "HTML_ERROR", e.getMessage());
        }
    }

    /**
     * Abre a página de cada vaga para capturar a descrição — sem ela o matching
     * não pontua tecnologias, salário nem detecta remoto/híbrido — e o título real (h1).
     */
    private List<ExternalJob> enrichDescriptions(List<ExternalJob> jobs) {
        List<ExternalJob> enriched = new ArrayList<>(jobs.size());
        int fetched = 0;
        for (ExternalJob job : jobs) {
            if (fetched >= MAX_DETAIL_FETCHES || detailTitles.containsKey(job.sourceUrl())) {
                enriched.add(job);
                continue;
            }
            Detail detail = fetchDetail(job.sourceUrl());
            fetched++;
            if (detail == null) {
                // Falha na leitura: não marca como lida, para tentar de novo na próxima coleta
                enriched.add(job);
            } else {
                detailTitles.put(job.sourceUrl(), detail.title() == null ? "" : detail.title());
                enriched.add(new ExternalJob(
                        job.externalId(), detail.title() != null ? detail.title() : job.title(),
                        detail.description(), job.location(),
                        job.applyUrl(), job.sourceUrl(), job.publishedAt(), job.companyName()));
            }
            try {
                Thread.sleep(DETAIL_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return enriched;
    }

    /** Título (h1, quando serve de título) e descrição da página da vaga; null se a página não pôde ser lida. */
    private record Detail(String title, String description) {
    }

    private Detail fetchDetail(String url) {
        try {
            Document doc = Jsoup.parse(httpClient.get(url, true), url);
            // Antes de remover cabeçalhos: em muitos sites o h1 fica dentro de <header>
            Element heading = doc.selectFirst("article h1, main h1, h1");
            String title = heading != null && validTitle(heading.text()) ? heading.text().trim() : null;

            Element content = firstNonNull(
                    doc.selectFirst("article"),
                    doc.selectFirst("div.entry-content"),
                    doc.selectFirst("main"),
                    doc.body());
            String description = null;
            if (content != null) {
                content.select("script, style, nav, header, footer, aside").remove();
                String text = content.text().trim();
                if (!text.isBlank()) {
                    description = text.length() > MAX_DESCRIPTION_CHARS ? text.substring(0, MAX_DESCRIPTION_CHARS) : text;
                }
            }
            return new Detail(title, description);
        } catch (Exception e) {
            log.debug("HTML: página da vaga indisponível em {}: {}", url, e.getMessage());
            return null;
        }
    }

    /** Título para o link de uma vaga na listagem (veja a ordem de preferência no comentário da classe). */
    private String cardTitle(Element link, String href, Config config) {
        String fromDetail = detailTitles.get(href);
        if (validTitle(fromDetail)) {
            return fromDetail;
        }
        if (config.titleFromSlug()) {
            String fromSlug = slugTitle(href);
            if (validTitle(fromSlug)) {
                return fromSlug;
            }
        }
        // Cabeçalho ou elemento marcado como título dentro do link (ex.: <p class="…cardTitle…"> na CloudWalk)
        Element heading = link.selectFirst("h1, h2, h3, h4, h5, h6, [class*=title]");
        return firstNonBlank(link.attr("title"), heading != null ? heading.text() : null, link.text());
    }

    private static boolean validTitle(String title) {
        if (title == null) return false;
        int length = title.trim().length();
        return length >= MIN_TITLE_CHARS && length <= MAX_TITLE_CHARS;
    }

    /** Último trecho do caminho do link como título: ".../2026/11/16/trainee-sotreq-2027/" → "Trainee Sotreq 2027". */
    static String slugTitle(String href) {
        String path;
        try {
            path = java.net.URI.create(href).getPath();
        } catch (RuntimeException e) {
            return null;
        }
        if (path == null) return null;
        String[] segments = path.split("/");
        String slug = null;
        for (int i = segments.length - 1; i >= 0 && slug == null; i--) {
            if (!segments[i].isBlank()) slug = segments[i];
        }
        if (slug == null) return null;
        slug = slug.replaceAll("\\.[A-Za-z0-9]{2,5}$", "");
        StringBuilder title = new StringBuilder();
        for (String word : slug.split("[-_]+")) {
            if (word.isBlank()) continue;
            if (!title.isEmpty()) title.append(' ');
            title.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return title.isEmpty() ? null : title.toString();
    }

    private Element firstNonNull(Element... elements) {
        for (Element element : elements) {
            if (element != null) return element;
        }
        return null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    /**
     * Configuração da fonte: "filtro|details|location=Brasil|title=slug|pages=3|pageParam=Page" ou
     * "regex:...|details". A paginação só vale com os dois parâmetros: {@code pages=N} (máximo 10) e
     * {@code pageParam=nome} (nome do parâmetro de página do site; no InfoJobs é "Page").
     */
    private record Config(String contains, Pattern regex, boolean fetchDetails, String defaultLocation,
                          boolean titleFromSlug, int pages, String pageParam) {

        static Config parse(String configuration) {
            String contains = "vaga";
            Pattern regex = null;
            boolean details = false;
            String location = null;
            boolean titleFromSlug = false;
            int pages = 1;
            String pageParam = null;

            if (configuration != null && !configuration.isBlank()) {
                String[] parts = configuration.split("\\|");
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i].trim();
                    if (part.isEmpty()) {
                        continue;
                    }
                    if (part.equalsIgnoreCase("details")) {
                        details = true;
                    } else if (part.equalsIgnoreCase("title=slug")) {
                        titleFromSlug = true;
                    } else if (part.toLowerCase().startsWith("pages=")) {
                        try {
                            pages = Math.max(1, Math.min(MAX_PAGES, Integer.parseInt(part.substring("pages=".length()).trim())));
                        } catch (NumberFormatException e) {
                            pages = 1;
                        }
                    } else if (part.toLowerCase().startsWith("pageparam=")) {
                        pageParam = part.substring("pageparam=".length()).trim();
                    } else if (part.toLowerCase().startsWith("location=")) {
                        location = part.substring("location=".length()).trim();
                    } else if (part.toLowerCase().startsWith("regex:")) {
                        regex = Pattern.compile(part.substring("regex:".length()).trim());
                        contains = null;
                    } else if (i == 0) {
                        contains = part;
                    }
                }
            }
            if (pageParam == null || pageParam.isBlank()) {
                pages = 1; // sem o nome do parâmetro não há como pedir a página seguinte
            }
            return new Config(contains, regex, details, location, titleFromSlug, pages, pageParam);
        }

        /** URL da página N da listagem (a primeira é o próprio endpoint). */
        String pageUrl(String endpoint, int page) {
            if (page <= 1) {
                return endpoint;
            }
            return endpoint + (endpoint.contains("?") ? "&" : "?") + pageParam + "=" + page;
        }

        boolean matches(String href) {
            return regex != null ? regex.matcher(href).find() : href.contains(contains);
        }
    }
}
