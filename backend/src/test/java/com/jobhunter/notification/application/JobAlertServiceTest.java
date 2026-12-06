package com.jobhunter.notification.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.application.JobNormalizer;
import com.jobhunter.job.domain.Job;
import com.jobhunter.matching.application.PrioritySearchProperties;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.personalization.application.PersonalizationService.Outcome;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Supressão de alerta repetido: só a MESMA vaga é calada, não outra vaga da mesma empresa. */
class JobAlertServiceTest {

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final UserJobStateRepository states = mock(UserJobStateRepository.class);
    private final NotificationTemplates templates = mock(NotificationTemplates.class);
    private final NotificationChannels channels = mock(NotificationChannels.class);
    private final PrioritySearchProperties prioritySearch = mock(PrioritySearchProperties.class);
    private final JobAlertService alerts = new JobAlertService(notifications, states, templates, channels,
            prioritySearch, new JobNormalizer(), 60);

    private final UUID userId = UUID.randomUUID();
    private final Company company = new Company("BairesDev", "bairesdev", "DISCOVERED", 3, null);
    private final Outcome outcome = mock(Outcome.class, RETURNS_DEEP_STUBS);

    @BeforeEach
    void setUp() {
        when(outcome.visible()).thenReturn(true);
        when(outcome.result().score()).thenReturn(80);
        when(outcome.context().user().getId()).thenReturn(userId);
        when(outcome.match().isUrgent()).thenReturn(false);
        when(outcome.state()).thenReturn(null);
        when(channels.canNotify(userId)).thenReturn(true);
        when(templates.newJobMessage(any(), any(), anyInt(), any())).thenReturn("vaga nova");
    }

    private Job job(Company owner, String title, String location) {
        Job job = new Job(owner.getId(), UUID.randomUUID(), "li-" + UUID.randomUUID(), title,
                "https://example.com/" + UUID.randomUUID(), "identidade", "conteudo");
        job.setLocation(location);
        return job;
    }

    private void alreadyNotified(Company owner, Job... notified) {
        when(notifications.findNotifiedJobsOfCompany(userId, owner.getId())).thenReturn(List.of(notified));
    }

    @Test
    void outraVagaDaMesmaEmpresaGeraAlerta() {
        // Os dois títulos normalizam para a mesma categoria ("Software Engineer"): antes o segundo era calado
        alreadyNotified(company, job(company, "Desenvolvedor Java Junior - Trabalho Remoto", "Brasil"));

        int queued = alerts.alert(job(company, "Desenvolvedor React Junior - Trabalho Remoto", "Brasil"), company, List.of(outcome));

        assertThat(queued).isEqualTo(1);
        verify(notifications).save(any(Notification.class));
    }

    @Test
    void mesmaVagaVindaDeOutraFonteNaoRepeteOAlerta() {
        alreadyNotified(company, job(company, "Desenvolvedor Java Júnior", "São Paulo, SP"));

        int queued = alerts.alert(job(company, "Desenvolvedor Java Junior", "Sao Paulo, Brazil"), company, List.of(outcome));

        assertThat(queued).isZero();
        verify(notifications, never()).save(any(Notification.class));
    }

    @Test
    void mesmoTituloEmOutraCidadeGeraAlerta() {
        alreadyNotified(company, job(company, "Desenvolvedor Java Júnior", "Rio de Janeiro, RJ"));

        assertThat(alerts.alert(job(company, "Desenvolvedor Java Júnior", "São Paulo, SP"), company, List.of(outcome)))
                .isEqualTo(1);
    }

    @Test
    void mesmoTituloEmAgregadorSemEmpresaRealGeraAlerta() {
        Company aggregator = new Company("InfoJobs (busca)", "infojobs-busca", "AGGREGATOR", 2, null);
        alreadyNotified(aggregator, job(aggregator, "Desenvolvedor Júnior", "Brasil"));

        assertThat(alerts.alert(job(aggregator, "Desenvolvedor Júnior", "Brasil"), aggregator, List.of(outcome)))
                .isEqualTo(1);
    }
}

