package com.jobhunter.shared.http;

import java.io.IOException;
import java.time.Instant;

/**
 * O site respondeu HTTP 429 (ou está em pausa por um 429 recente). Não adianta insistir: a próxima tentativa
 * só deve acontecer depois de {@link #retryAt()}.
 */
public class RateLimitedException extends IOException {

    private final String host;
    private final Instant retryAt;

    public RateLimitedException(String host, Instant retryAt, boolean fromCooldown) {
        super((fromCooldown ? "Em pausa por limite de requisições (429) de " : "HTTP 429 (limite de requisições) em ")
                + host + "; nova tentativa a partir de " + retryAt);
        this.host = host;
        this.retryAt = retryAt;
    }

    public String host() {
        return host;
    }

    public Instant retryAt() {
        return retryAt;
    }
}

