package com.jobhunter.notification.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.notification.infrastructure.telegram.TelegramClient;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.preferences.domain.UserSettings;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Para onde vão as notificações de cada usuário. Hoje: Telegram (chat próprio; o dono herda TELEGRAM_CHAT_ID). */
@Component
public class NotificationChannels {

    public static final String TELEGRAM = "TELEGRAM";

    private final UserSettingsService settings;
    private final AccountService accounts;
    private final TelegramClient telegram;

    public NotificationChannels(UserSettingsService settings, AccountService accounts, TelegramClient telegram) {
        this.settings = settings;
        this.accounts = accounts;
        this.telegram = telegram;
    }

    /** Usuário quer receber e tem para onde receber. */
    public boolean canNotify(UUID userId) {
        UserSettings s = settings.channelFor(userId);
        return s.isNotificationsEnabled() && hasChannel(userId);
    }

    /** Há canal configurado (independe de o usuário querer alertas imediatos — usado pelo resumo diário). */
    public boolean hasChannel(UUID userId) {
        return telegram.isEnabled() && telegramChatFor(userId) != null;
    }

    /** Chat do usuário; nulo se ele não configurou (o dono usa TELEGRAM_CHAT_ID como padrão). */
    public String telegramChatFor(UUID userId) {
        UUID target = userId == null ? accounts.owner().getId() : userId;
        String chat = settings.channelFor(target).getTelegramChatId();
        if (chat != null) {
            return chat;
        }
        return target.equals(accounts.owner().getId()) ? telegram.defaultChatId() : null;
    }
}
