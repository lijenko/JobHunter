package com.jobhunter.notification.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.notification.infrastructure.telegram.TelegramClient;
import com.jobhunter.shared.mail.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Worker de notificações: processa a fila (outbox) e envia com retry/backoff, pelo canal de cada notificação
 * (Telegram por padrão; e-mail para o resumo diário de quem não usa Telegram).
 */
@Service
public class NotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);

    private final NotificationRepository notificationRepository;
    private final TelegramClient telegramClient;
    private final NotificationChannels channels;
    private final MailService mail;
    private final AccountService accounts;

    public NotificationWorker(NotificationRepository notificationRepository, TelegramClient telegramClient,
                              NotificationChannels channels, MailService mail, AccountService accounts) {
        this.notificationRepository = notificationRepository;
        this.telegramClient = telegramClient;
        this.channels = channels;
        this.mail = mail;
        this.accounts = accounts;
    }

    // Espera o fim do startup (seeds, reavaliação) antes do primeiro envio
    @Scheduled(fixedDelayString = "${job-hunter.notifications.worker-delay-ms:15000}",
            initialDelayString = "${job-hunter.notifications.initial-delay-ms:60000}")
    @Transactional
    public void processQueue() {
        List<Notification> due = notificationRepository.findDueNotifications(Instant.now());
        for (Notification notification : due) {
            try {
                deliver(notification);
                notification.markDelivered();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                notification.markFailed("Interrompido: " + e.getMessage());
            } catch (Exception e) {
                log.warn("Falha ao enviar notificação {}: {}", notification.getId(), e.getMessage());
                notification.markFailed(e.getMessage());
            }
            notificationRepository.save(notification);
        }
    }

    void deliver(Notification notification) throws Exception {
        if (NotificationChannels.EMAIL.equals(notification.getChannel())) {
            AppUser user = accounts.findById(notification.getUserId())
                    .orElseThrow(() -> new IllegalStateException("Destinatário não existe mais"));
            mail.send(user.getEmail(), subject(notification), notification.getMessage());
            return;
        }
        // Cada usuário recebe no próprio chat (notificações antigas, sem usuário, vão para o dono)
        telegramClient.sendMessage(channels.telegramChatFor(notification.getUserId()), notification.getMessage());
    }

    private static String subject(Notification notification) {
        return "DIGEST".equals(notification.getKind()) ? "Seu radar de vagas de hoje — HeadHunter AI"
                : "Nova vaga — HeadHunter AI";
    }
}