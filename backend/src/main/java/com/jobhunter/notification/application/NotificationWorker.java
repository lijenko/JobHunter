package com.jobhunter.notification.application;

import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.notification.infrastructure.telegram.TelegramClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Worker de notificações: processa a fila (outbox) e envia com retry/backoff.
 */
@Service
public class NotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);

    private final NotificationRepository notificationRepository;
    private final TelegramClient telegramClient;
    private final NotificationChannels channels;

    public NotificationWorker(NotificationRepository notificationRepository, TelegramClient telegramClient,
                              NotificationChannels channels) {
        this.notificationRepository = notificationRepository;
        this.telegramClient = telegramClient;
        this.channels = channels;
    }

    // Espera o fim do startup (seeds, reavaliação) antes do primeiro envio
    @Scheduled(fixedDelayString = "${job-hunter.notifications.worker-delay-ms:15000}",
            initialDelayString = "${job-hunter.notifications.initial-delay-ms:60000}")
    @Transactional
    public void processQueue() {
        List<Notification> due = notificationRepository.findDueNotifications(Instant.now());
        for (Notification notification : due) {
            try {
                // Cada usuário recebe no próprio chat (notificações antigas, sem usuário, vão para o dono)
                telegramClient.sendMessage(channels.telegramChatFor(notification.getUserId()), notification.getMessage());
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
}

