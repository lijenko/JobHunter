package com.jobhunter.shared.http;

import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HostRateLimiterTest {
    private HostRateLimiter limiter() {
        return new HostRateLimiter(120, 1800, 0, 0, 0);
    }

    @Test
    void chaveAgrupaSubdominiosDoMesmoSite() {
        assertThat(HostRateLimiter.hostKey("www.linkedin.com")).isEqualTo("linkedin.com");
        assertThat(HostRateLimiter.hostKey("br.linkedin.com")).isEqualTo("linkedin.com");
        assertThat(HostRateLimiter.hostKey("employability-portal.gupy.io")).isEqualTo("gupy.io");
        assertThat(HostRateLimiter.hostKey("portal.gupy.io")).isEqualTo("gupy.io");
        assertThat(HostRateLimiter.hostKey("www.vagas.com.br")).isEqualTo("vagas.com.br");
        assertThat(HostRateLimiter.hostKeyOfUrl("https://www.linkedin.com/jobs-guest/jobs/api/x?start=0"))
                .isEqualTo("linkedin.com");
    }

    @Test
    void depoisDe429ODominioFicaEmPausaENenhumaRequisicaoSai() throws Exception {
        HostRateLimiter limiter = limiter();
        limiter.acquire("www.linkedin.com");

        Instant until = limiter.onRateLimited("www.linkedin.com", null);
        assertThat(until).isAfter(Instant.now().plusSeconds(110));
        assertThat(limiter.cooldownUntil("https://www.linkedin.com/jobs-guest/x")).contains(until);

        assertThatThrownBy(() -> limiter.acquire("br.linkedin.com")).isInstanceOf(RateLimitedException.class);
        limiter.acquire("portal.gupy.io");
        assertThat(limiter.cooldownUntil("https://portal.gupy.io/job-search/term=java")).isEmpty();
    }

    @Test
    void pausaDobraACada429SeguidoAteOMaximoERespeitaRetryAfter() {
        HostRateLimiter limiter = limiter();
        Instant first = limiter.onRateLimited("linkedin.com", null);
        Instant second = limiter.onRateLimited("linkedin.com", null);
        assertThat(Duration.between(Instant.now(), second)).isGreaterThan(Duration.ofSeconds(230));
        assertThat(second).isAfter(first);
        for (int i = 0; i < 10; i++) limiter.onRateLimited("linkedin.com", null);
        assertThat(Duration.between(Instant.now(), limiter.cooldownUntil("https://linkedin.com/").orElseThrow()))
                .isLessThanOrEqualTo(Duration.ofSeconds(1800));

        Instant withHeader = limiter.onRateLimited("gupy.io", Duration.ofSeconds(900));
        assertThat(Duration.between(Instant.now(), withHeader)).isGreaterThan(Duration.ofSeconds(890));
    }

    @Test
    void lerRetryAfterEmSegundosOuData() {
        assertThat(HostRateLimiter.parseRetryAfter("120")).isEqualTo(Duration.ofSeconds(120));
        assertThat(HostRateLimiter.parseRetryAfter(null)).isNull();
        assertThat(HostRateLimiter.parseRetryAfter("lixo")).isNull();
        String httpDate = DateTimeFormatter.RFC_1123_DATE_TIME
                .format(ZonedDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        assertThat(HostRateLimiter.parseRetryAfter(httpDate)).isBetween(Duration.ofSeconds(240), Duration.ofSeconds(301));
    }

    @Test
    void espacamentoMinimoEntreRequisicoesDoMesmoDominio() throws Exception {
        HostRateLimiter limiter = new HostRateLimiter(120, 1800, 200, 0, 0);
        long start = System.nanoTime();
        limiter.acquire("www.linkedin.com");
        limiter.acquire("www.linkedin.com");
        limiter.acquire("www.linkedin.com");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(380));
    }

    @Test
    void fonteAdiadaPor429NaoContaFalhaEFonteQuebradaEspacaAsTentativas() {
        JobSource source = new JobSource(UUID.randomUUID(), "LinkedIn: teste", SourceType.LINKEDIN,
                "https://www.linkedin.com/jobs-guest/x", 3600);
        Instant now = Instant.now();
        Instant until = now.plusSeconds(600);
        source.postpone(until, 30);
        assertThat(source.getNextRunAt()).isEqualTo(until.plusSeconds(30));
        assertThat(source.getConsecutiveFailures()).isZero();

        for (int i = 0; i < 5; i++) source.markFailure(now, 0);
        assertThat(source.getCircuitOpenUntil()).isEqualTo(now.plusSeconds(1800));
        assertThat(source.getNextRunAt()).isEqualTo(source.getCircuitOpenUntil());
        source.markFailure(now, 0);
        assertThat(source.getCircuitOpenUntil()).isEqualTo(now.plusSeconds(3600));
        for (int i = 0; i < 20; i++) source.markFailure(now, 0);
        assertThat(source.getCircuitOpenUntil()).isEqualTo(now.plusSeconds(24 * 3600));
    }
}

