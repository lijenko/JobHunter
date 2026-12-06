package com.jobhunter.shared.config;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class LinkedInPublishedDateBackfillTest {

    @Test
    void dataGravadaAMeiaNoiteUtcViraOInicioDoMesmoDiaNoBrasil() {
        // "2026-11-24" gravado à meia-noite UTC aparecia como 23/11 (21h da véspera em São Paulo)
        assertThat(LinkedInPublishedDateBackfill.startOfDayInBrazil(Instant.parse("2026-11-24T00:00:00Z")))
                .isEqualTo(Instant.parse("2026-11-24T03:00:00Z"));
    }

    @Test
    void dataJaCorrigidaOuComHorarioNaoMuda() {
        // Rodar de novo não desloca a data outra vez
        Instant corrected = Instant.parse("2026-11-24T03:00:00Z");
        assertThat(LinkedInPublishedDateBackfill.startOfDayInBrazil(corrected)).isEqualTo(corrected);
        Instant withTime = Instant.parse("2026-11-18T13:23:23.426Z");
        assertThat(LinkedInPublishedDateBackfill.startOfDayInBrazil(withTime)).isEqualTo(withTime);
    }
}

