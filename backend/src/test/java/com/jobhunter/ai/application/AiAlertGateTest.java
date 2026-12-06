package com.jobhunter.ai.application;

import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.application.JobAlertService;
import com.jobhunter.personalization.application.PersonalizationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AiAlertGateTest {

    private final AiGateway gateway = mock(AiGateway.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final PersonalizationService personalization = mock(PersonalizationService.class);
    private final JobAlertService alerts = mock(JobAlertService.class);
    private final AiAlertGate gate = new AiAlertGate(gateway, jobs, companies, personalization, alerts, 15);

    private static AiProperties props(boolean autoAnalyze) {
        return new AiProperties(true, null, "k", null, null, null, null, null, autoAnalyze, null, null, null, null);
    }

    private static Job job(Instant firstSeen) {
        Job job = new Job(null, UUID.randomUUID(), "x", "Dev Java Jr", "https://x", "i", "c");
        ReflectionTestUtils.setField(job, "firstSeenAt", firstSeen);
        return job;
    }

    @Test
    void vagaNovaEsperaALeituraSoComIaLigada() {
        Job nova = job(Instant.now());
        when(gateway.enabled()).thenReturn(false);
        when(gateway.properties()).thenReturn(props(true));
        assertThat(gate.shouldDefer(nova)).isFalse();

        when(gateway.enabled()).thenReturn(true);
        assertThat(gate.shouldDefer(nova)).isTrue();

        // Prazo esgotado, leitura automática desligada ou IA falhando: não espera
        assertThat(gate.shouldDefer(job(Instant.now().minus(Duration.ofMinutes(20))))).isFalse();
        when(gateway.properties()).thenReturn(props(false));
        assertThat(gate.shouldDefer(nova)).isFalse();
        when(gateway.properties()).thenReturn(props(true));
        nova.markAiFailure();
        nova.markAiFailure();
        nova.markAiFailure();
        assertThat(gate.shouldDefer(nova)).isFalse();

        // Já lida para o conteúdo atual: não espera
        Job lida = job(Instant.now());
        lida.applyAiInsight("{\"techRole\":true,\"roleArea\":\"BACKEND\"}");
        assertThat(gate.shouldDefer(lida)).isFalse();
    }

    @Test
    void depoisDaLeituraAlertaSoVagaRecente() {
        gate.afterInsight(job(Instant.now().minus(Duration.ofHours(2))), null, List.of());
        verify(alerts, times(1)).alert(any(), any(), anyList());
        gate.afterInsight(job(Instant.now().minus(Duration.ofDays(3))), null, List.of());
        verify(alerts, times(1)).alert(any(), any(), anyList()); // backlog antigo: sem alerta retroativo
    }

    @Test
    void prazoEsgotadoLiberaOAlertaUmaVez() {
        when(gateway.enabled()).thenReturn(true);
        Job atrasada = job(Instant.now().minus(Duration.ofMinutes(30)));
        when(jobs.findAwaitingAiAlert(any(), any())).thenReturn(List.of(atrasada));
        when(personalization.evaluateForAllUsers(eq(atrasada), any())).thenReturn(List.of());

        gate.releaseExpired();
        gate.releaseExpired();

        verify(alerts, times(1)).alert(eq(atrasada), any(), anyList());
    }
}
