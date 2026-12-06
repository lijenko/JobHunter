package com.jobhunter.notification.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import com.jobhunter.matching.application.PrioritySearchProperties;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.personalization.application.PersonalizationService.Outcome;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Decide, POR USUÁRIO, se uma vaga avaliada vira notificação e a coloca na fila (outbox).
 *
 * <p>Regras: vaga visível pelas regras do usuário e não descartada; nunca notificada a ele; score dele
 * ≥ {@code minimum-notification-score}; publicada nos últimos 14 dias (30 para urgentes) quando a data é
 * conhecida; a mesma vaga (empresa + título) não chegou a ele por outra fonte; ele tem canal configurado e
 * notificações ligadas. Cada notificação tem chave única usuário + canal + vaga.</p>
 */
@Service
public class JobAlertService {

    private static final Logger log = LoggerFactory.getLogger(JobAlertService.class);
    /** Janela de novidade alinhada ao filtro f_TPR das buscas (14 dias). */
    private static final Duration NOTIFY_MAX_AGE = Duration.ofDays(14);

    private final NotificationRepository notifications;
    private final UserJobStateRepository states;
    private final NotificationTemplates templates;
    private final NotificationChannels channels;
    private final PrioritySearchProperties prioritySearch;
    private final com.jobhunter.job.application.JobNormalizer normalizer;
    private final int minimumNotificationScore;

    public JobAlertService(NotificationRepository notifications, UserJobStateRepository states,
                           NotificationTemplates templates, NotificationChannels channels,
                           PrioritySearchProperties prioritySearch,
                           com.jobhunter.job.application.JobNormalizer normalizer,
                           @Value("${job-hunter.matching.minimum-notification-score:60}") int minimumNotificationScore) {
        this.notifications = notifications;
        this.states = states;
        this.templates = templates;
        this.channels = channels;
        this.prioritySearch = prioritySearch;
        this.normalizer = normalizer;
        this.minimumNotificationScore = minimumNotificationScore;
    }

    /** @return quantas notificações foram enfileiradas */
    public int alert(Job job, Company company, List<Outcome> outcomes) {
        int queued = 0;
        for (Outcome outcome : outcomes) {
            if (shouldNotify(job, company, outcome)) {
                enqueue(job, company, outcome);
                queued++;
            }
        }
        return queued;
    }

    private boolean shouldNotify(Job job, Company company, Outcome outcome) {
        if (outcome.result() == null || !outcome.visible()) {
            return false;
        }
        UUID userId = outcome.context().user().getId();
        UserJobState state = outcome.state();
        if (state != null && (state.isDiscarded() || state.isNotified())) {
            return false;
        }
        if (outcome.result().score() < minimumNotificationScore) {
            return false;
        }
        boolean urgent = outcome.match().isUrgent();
        Duration maxAge = urgent ? Duration.ofDays(prioritySearch.maxAgeDays()) : NOTIFY_MAX_AGE;
        Instant published = job.getPublishedAt();
        if (published != null && published.isBefore(Instant.now().minus(maxAge))) {
            return false;
        }
        if (!channels.canNotify(userId)) {
            return false;
        }
        if (notifications.existsByDedupeKey(Notification.dedupeKey(userId, NotificationChannels.TELEGRAM, job.getId()))) {
            return false;
        }
        if (alreadyNotifiedSamePosting(userId, job, company)) {
            log.info("Notificação suprimida (mesma vaga já enviada por outra fonte): {}", job.getTitle());
            return false;
        }
        return true;
    }

    /**
     * A MESMA vaga já chegou ao usuário por outra fonte: mesma empresa, mesmo título (sem acentos nem
     * pontuação) e mesma cidade (ou cidade não informada). Vagas diferentes da mesma empresa — "Desenvolvedor
     * Java Júnior" e "Desenvolvedor React Júnior" — são avisadas separadamente. Não se aplica à "empresa" de
     * um agregador, onde o mesmo título é de empresas diferentes.
     */
    private boolean alreadyNotifiedSamePosting(UUID userId, Job job, Company company) {
        if (job.getTitle() == null || (company != null && "AGGREGATOR".equalsIgnoreCase(company.getCategory()))) {
            return false;
        }
        String titleKey = normalizer.dedupKey(job.getTitle());
        return notifications.findNotifiedJobsOfCompany(userId, job.getCompanyId()).stream()
                .filter(other -> !other.getId().equals(job.getId()))
                .anyMatch(other -> normalizer.dedupKey(other.getTitle()).equals(titleKey)
                        && normalizer.samePlace(other.getTitle(), other.getLocation(), job.getTitle(), job.getLocation()));
    }

    private void enqueue(Job job, Company company, Outcome outcome) {
        UUID userId = outcome.context().user().getId();
        boolean urgent = outcome.match().isUrgent();
        int score = outcome.result().score();
        String message = urgent
                ? templates.urgentJobMessage(job, company, score, outcome.result().reasons())
                : templates.newJobMessage(job, company, score, outcome.result().reasons());
        if (urgent) {
            log.info("🚨 URGÊNCIA para {}: {} — {}", outcome.context().user().getEmail(),
                    company != null ? company.getName() : job.getCompanyId(), job.getTitle());
        }
        notifications.save(new Notification(userId, job.getId(), NotificationChannels.TELEGRAM,
                urgent ? "URGENT" : "NEW", message));
        UserJobState state = outcome.state() != null ? outcome.state() : new UserJobState(userId, job.getId());
        state.markNotified();
        states.save(state);
    }
}
