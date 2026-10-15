package com.jobhunter.profile.application;

import java.util.UUID;

/** Publicado quando o perfil de um usuário muda de forma que afeta o matching. */
public record ProfileChangedEvent(UUID userId, int version, String reason) {
}