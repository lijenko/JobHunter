package com.jobhunter.profile.application;

/** Publicado quando o perfil muda de forma que afeta o matching. */
public record ProfileChangedEvent(int version, String reason) {
}
