package com.jobhunter.job.infrastructure;

import com.jobhunter.job.domain.Job;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class JobRetentionQueryTest {

    @Autowired
    private JobRepository jobRepository;

    private static final int MIN = 60;

    private Job newJob(String title, Instant publishedAt, boolean favorite) {
        return newJob(title, publishedAt, favorite, 80);
    }

    private Job newJob(String title, Instant publishedAt, boolean favorite, Integer score) {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID().toString(),
                title, "https://example.com/apply", UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setPublishedAt(publishedAt);
        job.setFavorite(favorite);
        job.setMatchScore(score);
        jobRepository.saveAndFlush(job);
        return job;
    }

    @Test
    void removeApenasVagasPublicadasHaMaisDeTrintaDias() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));

        Job antiga = newJob("Vaga antiga", Instant.now().minus(Duration.ofDays(45)), false);
        Job recente = newJob("Vaga recente", Instant.now().minus(Duration.ofDays(5)), false);

        assertThat(jobRepository.countExpired(cutoff, MIN, true)).isEqualTo(1);

        int removed = jobRepository.deleteExpired(cutoff, MIN, true);

        assertThat(removed).isEqualTo(1);
        assertThat(jobRepository.findById(antiga.getId())).isEmpty();
        assertThat(jobRepository.findById(recente.getId())).isPresent();
    }

    @Test
    void preservaFavoritasQuandoKeepFavoritesHabilitado() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        Job favorita = newJob("Vaga favorita antiga", Instant.now().minus(Duration.ofDays(60)), true);

        assertThat(jobRepository.countExpired(cutoff, MIN, true)).isZero();
        assertThat(jobRepository.deleteExpired(cutoff, MIN, true)).isZero();
        assertThat(jobRepository.findById(favorita.getId())).isPresent();

        assertThat(jobRepository.deleteExpired(cutoff, MIN, false)).isEqualTo(1);
        assertThat(jobRepository.findById(favorita.getId())).isEmpty();
    }

    @Test
    void usaFirstSeenAtQuandoNaoHaDataDePublicacao() {
        // publishedAt nulo + firstSeenAt de agora => não deve ser removida
        Job semData = newJob("Vaga sem data", null, false);

        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        assertThat(jobRepository.countExpired(cutoff, MIN, true)).isZero();

        // com corte no futuro, o fallback de firstSeenAt entra em ação
        assertThat(jobRepository.countExpired(Instant.now().plus(Duration.ofDays(1)), MIN, true)).isEqualTo(1);
        assertThat(jobRepository.deleteExpired(Instant.now().plus(Duration.ofDays(1)), MIN, true)).isEqualTo(1);
        assertThat(jobRepository.findById(semData.getId())).isEmpty();
    }

    @Test
    void removeVagasComScoreAbaixoDoMinimo() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        Job baixa = newJob("Score baixo", Instant.now().minus(Duration.ofDays(2)), false, 59);
        Job semScore = newJob("Sem score", Instant.now().minus(Duration.ofDays(2)), false, null);
        Job limite = newJob("Score no limite", Instant.now().minus(Duration.ofDays(2)), false, 60);
        Job favoritaBaixa = newJob("Favorita score baixo", Instant.now().minus(Duration.ofDays(2)), true, 10);

        assertThat(jobRepository.countExpired(cutoff, MIN, true)).isEqualTo(2);
        assertThat(jobRepository.deleteExpired(cutoff, MIN, true)).isEqualTo(2);

        assertThat(jobRepository.findById(baixa.getId())).isEmpty();
        assertThat(jobRepository.findById(semScore.getId())).isEmpty();
        assertThat(jobRepository.findById(limite.getId())).isPresent();
        assertThat(jobRepository.findById(favoritaBaixa.getId())).isPresent();
    }

    @Test
    void urgenciaNaoProtegeVagaComScoreBaixo() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        Job urgenteScoreBaixo = newJob("Trainee urgente", Instant.now().minus(Duration.ofDays(2)), false, 20);
        urgenteScoreBaixo.setUrgent(true);
        jobRepository.saveAndFlush(urgenteScoreBaixo);

        assertThat(jobRepository.deleteExpired(cutoff, MIN, true)).isEqualTo(1);
        assertThat(jobRepository.findById(urgenteScoreBaixo.getId())).isEmpty();
    }
}
