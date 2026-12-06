package com.jobhunter.tracking.application;

import com.jobhunter.notification.infrastructure.telegram.TelegramClient;
import com.jobhunter.tracking.domain.ApplicationEvent;
import com.jobhunter.tracking.domain.JobApplication;
import com.jobhunter.tracking.infrastructure.ApplicationEventRepository;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Lembretes da próxima etapa das candidaturas: avisa no Telegram quando faltam menos de 24 h.
 * Cada lembrete é enviado uma vez (reagendar a etapa libera um novo lembrete). Se o envio falhar,
 * tenta de novo no próximo ciclo.
 */
@Service
public class ApplicationReminderWorker {

    private static final Logger log = LoggerFactory.getLogger(ApplicationReminderWorker.class);
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("America/Sao_Paulo"));

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final TelegramClient telegram;
    private final com.jobhunter.notification.application.NotificationChannels channels;

    public ApplicationReminderWorker(JobApplicationRepository applications, ApplicationEventRepository events,
                                     TelegramClient telegram,
                                     com.jobhunter.notification.application.NotificationChannels channels) {
        this.applications = applications;
        this.events = events;
        this.telegram = telegram;
        this.channels = channels;
    }

    @Scheduled(fixedDelayString = "${job-hunter.applications.reminder-delay-ms:3600000}", initialDelay = 120000)
    @Transactional
    public void sendDueReminders() {
        if (!telegram.isEnabled()) {
            return;
        }
        Instant now = Instant.now();
        for (JobApplication a : applications.findByReminderSentFalseAndNextStepAtBefore(now.plus(Duration.ofHours(24)))) {
            if (!a.getStatus().isActive() || a.getNextStepAt().isBefore(now.minus(Duration.ofHours(12)))) {
                continue;
            }
            try {
                telegram.sendMessage(channels.telegramChatFor(a.getUserId()), message(a));
                a.setReminderSent(true);
                applications.save(a);
                events.save(new ApplicationEvent(a.getId(), ApplicationEvent.Type.REMINDER, null, null,
                        "Lembrete enviado: " + a.getNextStep()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Falha ao enviar lembrete da candidatura {}: {}", a.getId(), e.getMessage());
            }
        }
    }

    static String message(JobApplication a) {
        StringBuilder sb = new StringBuilder("⏰ Lembrete de candidatura\n\n");
        sb.append("🏢 ").append(a.getCompanyName()).append(" — ").append(a.getJobTitle()).append('\n');
        sb.append("📌 Etapa atual: ").append(a.getStatus().label()).append('\n');
        sb.append("➡️ Próximo passo: ").append(a.getNextStep() == null ? "(não informado)" : a.getNextStep()).append('\n');
        sb.append("🗓 Quando: ").append(FORMAT.format(a.getNextStepAt()));
        if (a.getRecruiterName() != null) {
            sb.append("\n👤 Recrutador(a): ").append(a.getRecruiterName());
        }
        return sb.toString();
    }
}
