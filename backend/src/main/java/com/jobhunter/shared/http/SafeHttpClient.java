package com.jobhunter.shared.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

@Component
public class SafeHttpClient {
    private static final Logger log = LoggerFactory.getLogger(SafeHttpClient.class);
    private static final int MAX_RETRIES = 3;
    private static final long BACKOFF_SECONDS = 5;
    private static final int MAX_BODY_SIZE = 5 * 1024 * 1024;
    private static final String BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final HostRateLimiter rateLimiter;

    public SafeHttpClient(HostRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    public String get(String url) throws IOException, InterruptedException {
        return get(url, false);
    }

    public String get(String url, boolean browserLike) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        validateUrl(uri);

        String userAgent = browserLike ? BROWSER_UA : "JobHunterBot/0.1 (job monitoring; contact via repository)";

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", userAgent)
                .header("Accept", "application/json, text/html, */*")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                .GET()
                .build();
        return send(request, url);
    }

    public String postJson(String url, String jsonBody) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        validateUrl(uri);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        return send(request, url);
    }

    private String send(HttpRequest request, String url) throws IOException, InterruptedException {
        String host = request.uri().getHost();
        IOException lastError = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            rateLimiter.acquire(host);
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    rateLimiter.onSuccess(host);
                    String body = response.body();
                    if (body != null && body.length() > MAX_BODY_SIZE) {
                        throw new IOException("Resposta excede tamanho máximo permitido");
                    }
                    return body;
                }
                if (status == 429) {
                    Instant until = rateLimiter.onRateLimited(host,
                            HostRateLimiter.parseRetryAfter(response.headers().firstValue("Retry-After").orElse(null)));
                    throw new RateLimitedException(HostRateLimiter.hostKey(host), until, false);
                }
                if (status == 408 || status >= 500) {
                    lastError = new IOException("HTTP " + status + " em " + url);
                    log.warn("Tentativa {} falhou com HTTP {} para {}", attempt, status, url);
                } else {
                    throw new HttpStatusException(status, "HTTP " + status + " em " + url);
                }
            } catch (RateLimitedException | HttpStatusException e) {
                throw e;
            } catch (IOException e) {
                lastError = e;
                log.warn("Tentativa {} falhou para {}: {}", attempt, url, e.getMessage());
            }
            if (attempt < MAX_RETRIES) {
                Thread.sleep(Duration.ofSeconds(BACKOFF_SECONDS * attempt).toMillis());
            }
        }
        throw lastError != null ? lastError : new IOException("Falha ao consultar " + url);
    }

    public static class HttpStatusException extends IOException {
        private final int status;

        public HttpStatusException(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private void validateUrl(URI uri) throws IOException {
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IOException("Protocolo não permitido: " + scheme);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IOException("Host inválido");
        }
        try {
            InetAddress address = InetAddress.getByName(host);
            if (address.isLoopbackAddress() || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                throw new IOException("Acesso a endereço interno bloqueado: " + host);
            }
        } catch (UnknownHostException e) {
            throw new IOException("Não foi possível resolver o host: " + host);
        }
    }
}

