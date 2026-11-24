package com.jobhunter.shared.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controle de taxa POR DOMÍNIO, compartilhado por todas as fontes (as ~40 buscas do LinkedIn batem no mesmo site):
 * <ul>
 *   <li><b>Espaçamento</b>: intervalo mínimo entre duas requisições ao mesmo domínio (LinkedIn e Gupy têm
 *       limites baixos para acesso anônimo).</li>
 *   <li><b>Pausa após 429</b>: o domínio fica em pausa pelo {@code Retry-After} informado ou, sem ele, por um
 *       tempo que dobra a cada 429 seguido (2 → 4 → 8 … até 30 min). Durante a pausa nenhuma requisição sai —
 *       as fontes daquele domínio são adiadas, não contadas como falha. Um sucesso zera a sequência.</li>
 * </ul>
 */
@Component
public class HostRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(HostRateLimiter.class);

    private final Duration baseCooldown;
    private final Duration maxCooldown;
    private final Map<String, Duration> minIntervals;
    private final Duration defaultInterval;

    private final Map<String, State> states = new ConcurrentHashMap<>();

    private static final class State {
        Instant nextSlot = Instant.EPOCH;
        Instant cooldownUntil = Instant.EPOCH;
        int strikes;
    }

    public HostRateLimiter(@Value("${job-hunter.http.rate-limit.base-cooldown-seconds:120}") long baseCooldownSeconds,
                           @Value("${job-hunter.http.rate-limit.max-cooldown-seconds:1800}") long maxCooldownSeconds,
                           @Value("${job-hunter.http.rate-limit.linkedin-interval-ms:2000}") long linkedinIntervalMs,
                           @Value("${job-hunter.http.rate-limit.gupy-interval-ms:1000}") long gupyIntervalMs,
                           @Value("${job-hunter.http.rate-limit.default-interval-ms:0}") long defaultIntervalMs) {
        this.baseCooldown = Duration.ofSeconds(Math.max(1, baseCooldownSeconds));
        this.maxCooldown = Duration.ofSeconds(Math.max(baseCooldownSeconds, maxCooldownSeconds));
        this.minIntervals = Map.of(
                "linkedin.com", Duration.ofMillis(Math.max(0, linkedinIntervalMs)),
                "gupy.io", Duration.ofMillis(Math.max(0, gupyIntervalMs)));
        this.defaultInterval = Duration.ofMillis(Math.max(0, defaultIntervalMs));
    }

    /** Domínio usado como chave: "www.linkedin.com" e "br.linkedin.com" → "linkedin.com"; "x.com.br" → "x.com.br". */
    public static String hostKey(String host) {
        if (host == null) return "";
        String h = host.toLowerCase(Locale.ROOT);
        String[] parts = h.split("\\.");
        if (parts.length <= 2) return h;
        String secondLevel = parts[parts.length - 2];
        boolean countrySecondLevel = parts[parts.length - 1].length() == 2
                && (secondLevel.equals("com") || secondLevel.equals("org") || secondLevel.equals("net")
                || secondLevel.equals("gov") || secondLevel.equals("co"));
        int keep = countrySecondLevel ? 3 : 2;
        return String.join(".", java.util.Arrays.copyOfRange(parts, parts.length - keep, parts.length));
    }

    public static String hostKeyOfUrl(String url) {
        try {
            return hostKey(URI.create(url).getHost());
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Até quando o domínio da URL está em pausa por 429 (vazio = liberado). */
    public Optional<Instant> cooldownUntil(String url) {
        State state = states.get(hostKeyOfUrl(url));
        if (state == null) return Optional.empty();
        synchronized (state) {
            return state.cooldownUntil.isAfter(Instant.now()) ? Optional.of(state.cooldownUntil) : Optional.empty();
        }
    }

    /**
     * Antes de cada requisição: falha na hora se o domínio está em pausa; senão espera a vez (espaçamento mínimo).
     */
    public void acquire(String host) throws RateLimitedException, InterruptedException {
        String key = hostKey(host);
        State state = states.computeIfAbsent(key, k -> new State());
        Duration interval = minIntervals.getOrDefault(key, defaultInterval);
        long waitMs;
        synchronized (state) {
            Instant now = Instant.now();
            if (state.cooldownUntil.isAfter(now)) {
                throw new RateLimitedException(key, state.cooldownUntil, true);
            }
            Instant slot = state.nextSlot.isAfter(now) ? state.nextSlot : now;
            state.nextSlot = slot.plus(interval);
            waitMs = Duration.between(now, slot).toMillis();
        }
        if (waitMs > 0) {
            Thread.sleep(waitMs);
        }
    }

    /** Resposta 2xx: zera a sequência de 429 do domínio. */
    public void onSuccess(String host) {
        State state = states.get(hostKey(host));
        if (state != null) {
            synchronized (state) {
                state.strikes = 0;
            }
        }
    }

    /**
     * Resposta 429: põe o domínio em pausa.
     *
     * @param retryAfter valor do cabeçalho Retry-After (pode ser nulo)
     * @return até quando o domínio fica em pausa
     */
    public Instant onRateLimited(String host, Duration retryAfter) {
        String key = hostKey(host);
        State state = states.computeIfAbsent(key, k -> new State());
        synchronized (state) {
            state.strikes++;
            Duration backoff = baseCooldown.multipliedBy(1L << Math.min(10, state.strikes - 1));
            Duration pause = retryAfter != null && retryAfter.compareTo(backoff) > 0 ? retryAfter : backoff;
            if (pause.compareTo(maxCooldown) > 0) pause = maxCooldown;
            Instant until = Instant.now().plus(pause);
            if (until.isAfter(state.cooldownUntil)) {
                state.cooldownUntil = until;
            }
            log.warn("HTTP 429 de {} ({}º seguido): requisições a esse domínio pausadas por {} min (até {}).",
                    key, state.strikes, Math.max(1, pause.toMinutes()), state.cooldownUntil);
            return state.cooldownUntil;
        }
    }

    /** Lê o Retry-After (segundos ou data HTTP). */
    static Duration parseRetryAfter(String value) {
        if (value == null || value.isBlank()) return null;
        String v = value.trim();
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(v)));
        } catch (NumberFormatException ignored) {
        }
        try {
            Instant at = java.time.ZonedDateTime.parse(v, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            Duration d = Duration.between(Instant.now(), at);
            return d.isNegative() ? Duration.ZERO : d;
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}

