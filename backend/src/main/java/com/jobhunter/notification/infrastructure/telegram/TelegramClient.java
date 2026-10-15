package com.jobhunter.notification.infrastructure.telegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Cliente da Bot API do Telegram (sendMessage).
 */
@Component
public class TelegramClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramClient.class);

    private final TelegramProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public TelegramClient(TelegramProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public boolean isEnabled() {
        return properties.enabled()
                && properties.botToken() != null && !properties.botToken().isBlank();
    }

    /** Chat padrão (TELEGRAM_CHAT_ID): usado pelo dono quando ele não configurou outro. */
    public String defaultChatId() {
        return properties.chatId() == null || properties.chatId().isBlank() ? null : properties.chatId();
    }

    public void sendMessage(String text) throws IOException, InterruptedException {
        sendMessage(defaultChatId(), text);
    }

    public void sendMessage(String chatId, String text) throws IOException, InterruptedException {
        if (!isEnabled() || chatId == null || chatId.isBlank()) {
            log.warn("Telegram desabilitado ou sem chat configurado; mensagem não enviada.");
            return;
        }
        String url = "https://api.telegram.org/bot" + properties.botToken() + "/sendMessage";
        String payload = objectMapper.writeValueAsString(Map.of(
                "chat_id", chatId,
                "text", text,
                "disable_web_page_preview", true
        ));

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Telegram respondeu HTTP " + response.statusCode() + ": " + response.body());
        }
        log.info("Notificação enviada ao Telegram");
    }
}

