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

/**
 * Cliente HTTP com timeout, retry com backoff e proteção contra SSRF.
 */
@Component
public class SafeHttpClient {

    private static final Logger log = LoggerFactory.getLogger(SafeHttpClient.class);
    private static final int MAX_RETRIES = 3;
    private static final long BACKOFF_SECONDS = 5;
    private static final int MAX_BODY_SIZE = 5 * 1024 * 1024; // 5 MB

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public String get(String url) throws IOException, InterruptedException {
        return get(url, false);
    }

    /**
     * @param browserLike quando true, usa user-agent de navegador (necessário para
     *                    fontes HTML que bloqueiam bots, como LinkedIn e Vagas.com).
     */
    public String get(String url, boolean browserLike) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        validateUrl(uri);

        String userAgent = browserLike
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
                : "JobHunterBot/0.1 (job monitoring; contact via repository)";

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", userAgent)
                .header("Accept", "application/json, text/html, */*")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                .GET()
                .build();

        IOException lastError = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    String body = response.body();
                    if (body != null && body.length() > MAX_BODY_SIZE) {
                        throw new IOException("Resposta excede tamanho máximo permitido");
                    }
                    return body;
                }
                // Erros passíveis de retry: 408, 429, 5xx
                if (status == 408 || status == 429 || status >= 500) {
                    lastError = new IOException("HTTP " + status + " em " + url);
                    log.warn("Tentativa {} falhou com HTTP {} para {}", attempt, status, url);
                } else {
                    throw new IOException("HTTP " + status + " em " + url);
                }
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

    /**
     * POST com corpo JSON — usado por APIs como Workday que exigem POST para busca.
     */
    public String postJson(String url, String jsonBody) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        validateUrl(uri);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        IOException lastError = null;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    return response.body();
                }
                if (status == 408 || status == 429 || status >= 500) {
                    lastError = new IOException("HTTP " + status + " em " + url);
                } else {
                    throw new IOException("HTTP " + status + " em " + url);
                }
            } catch (IOException e) {
                lastError = e;
            }
            if (attempt < MAX_RETRIES) {
                Thread.sleep(Duration.ofSeconds(BACKOFF_SECONDS * attempt).toMillis());
            }
        }
        throw lastError != null ? lastError : new IOException("Falha ao consultar " + url);
    }

    /**
     * Proteção SSRF: apenas HTTP/HTTPS e nenhum IP privado, loopback ou link-local.
     */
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

