package com.jobhunter.notification.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.domain.NotificationStatus;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.notification.infrastructure.telegram.TelegramClient;
import com.jobhunter.shared.mail.MailService;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationWorkerTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final TelegramClient telegram = mock(TelegramClient.class);
    private final NotificationChannels channels = mock(NotificationChannels.class);
    private final MailService mail = mock(MailService.class);
    private final AccountService accounts = mock(AccountService.class);
    private final NotificationWorker worker = new NotificationWorker(repository, telegram, channels, mail, accounts);

    @Test
    void entregaCadaNotificacaoPeloProprioCanal() throws Exception {
        UUID userId = UUID.randomUUID();
        AppUser user = new AppUser("ana@exemplo.com", "Ana", AppUser.Role.USER);
        when(accounts.findById(userId)).thenReturn(Optional.of(user));
        when(channels.telegramChatFor(userId)).thenReturn("123");
        Notification email = Notification.digest(userId, NotificationChannels.EMAIL, LocalDate.now(), "resumo");
        Notification tg = new Notification(userId, UUID.randomUUID(), NotificationChannels.TELEGRAM, "NEW", "vaga");
        when(repository.findDueNotifications(any(Instant.class))).thenReturn(List.of(email, tg));

        worker.processQueue();

        verify(mail).send(eq("ana@exemplo.com"), contains("radar"), eq("resumo"));
        verify(telegram).sendMessage("123", "vaga");
        verify(telegram, never()).sendMessage(anyString(), eq("resumo"));
        assertThat(email.getStatus()).isEqualTo(NotificationStatus.DELIVERED);
        assertThat(tg.getStatus()).isEqualTo(NotificationStatus.DELIVERED);
    }

    @Test
    void falhaDoSmtpViraNovaTentativa() {
        UUID userId = UUID.randomUUID();
        when(accounts.findById(userId)).thenReturn(Optional.of(new AppUser("bia@exemplo.com", null, AppUser.Role.USER)));
        doThrow(new MailSendException("SMTP fora")).when(mail).send(anyString(), anyString(), anyString());
        Notification email = Notification.digest(userId, NotificationChannels.EMAIL, LocalDate.now(), "resumo");
        when(repository.findDueNotifications(any(Instant.class))).thenReturn(List.of(email));

        worker.processQueue();

        assertThat(email.getStatus()).isEqualTo(NotificationStatus.RETRYING);
        assertThat(email.getLastError()).contains("SMTP fora");
    }
}
