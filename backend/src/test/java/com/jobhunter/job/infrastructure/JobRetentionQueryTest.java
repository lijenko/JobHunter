package com.jobhunter.job.infrastructure;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.account.infrastructure.AppUserRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.tracking.domain.JobApplication;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Retenção das vagas globais: só por idade; favoritas de qualquer usuário e vagas com candidatura ficam. */
@DataJpaTest
class JobRetentionQueryTest {

    @Autowired private JobRepository jobRepository;
    @Autowired private JobApplicationRepository applicationRepository;
    @Autowired private UserJobStateRepository stateRepository;
    @Autowired private AppUserRepository userRepository;

    private final Instant cutoff = Instant.now().minus(Duration.ofDays(30));

    private Job newJob(String title, Instant publishedAt) {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID().toString(),
                title, "https://example.com/apply", UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setPublishedAt(publishedAt);
        return jobRepository.saveAndFlush(job);
    }

    private AppUser user(String email) {
        return userRepository.saveAndFlush(new AppUser(email, null, AppUser.Role.USER));
    }

    @Test
    void removeApenasVagasPublicadasHaMaisDeTrintaDias() {
        Job antiga = newJob("Vaga antiga", Instant.now().minus(Duration.ofDays(45)));
        Job recente = newJob("Vaga recente", Instant.now().minus(Duration.ofDays(5)));

        assertThat(jobRepository.countExpired(cutoff, true)).isEqualTo(1);
        assertThat(jobRepository.deleteExpired(cutoff, true)).isEqualTo(1);

        assertThat(jobRepository.findById(antiga.getId())).isEmpty();
        assertThat(jobRepository.findById(recente.getId())).isPresent();
    }

    @Test
    void favoritaDeQualquerUsuarioPreservaAVaga() {
        Job favorita = newJob("Vaga favorita antiga", Instant.now().minus(Duration.ofDays(60)));
        UserJobState state = new UserJobState(user("b@test").getId(), favorita.getId());
        state.setFavorite(true);
        stateRepository.saveAndFlush(state);

        assertThat(jobRepository.deleteExpired(cutoff, true)).isZero();
        assertThat(jobRepository.findById(favorita.getId())).isPresent();

        // keep-favorites desligado: remove (e o estado do usuário vai junto, por cascata)
        assertThat(jobRepository.deleteExpired(cutoff, false)).isEqualTo(1);
        assertThat(jobRepository.findById(favorita.getId())).isEmpty();
    }

    @Test
    void usaFirstSeenAtQuandoNaoHaDataDePublicacao() {
        Job semData = newJob("Vaga sem data", null);
        assertThat(jobRepository.countExpired(cutoff, true)).isZero();
        assertThat(jobRepository.deleteExpired(Instant.now().plus(Duration.ofDays(1)), true)).isEqualTo(1);
        assertThat(jobRepository.findById(semData.getId())).isEmpty();
    }

    @Test
    void vagaComCandidaturaNuncaERemovida() {
        Job antiga = newJob("Vaga antiga com candidatura", Instant.now().minus(Duration.ofDays(90)));
        applicationRepository.saveAndFlush(new JobApplication(antiga.getId(), "Empresa", "Vaga", null));

        assertThat(jobRepository.deleteExpired(cutoff, false)).isZero();
        assertThat(jobRepository.findById(antiga.getId())).isPresent();
    }
}