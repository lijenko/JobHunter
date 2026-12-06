package com.jobhunter.matching.application;

import java.util.UUID;

/** Fornece o perfil efetivo de um usuário para o matching. */
public interface MatchProfileProvider {

    /** Perfil do usuário da requisição (ou do dono, em rotinas sem usuário autenticado). */
    MatchProfile current();

    /** Perfil de um usuário específico (rotinas em segundo plano). */
    MatchProfile forUser(UUID userId);

    /** Descarta o perfil em cache de um usuário (ex.: antes de reavaliar). */
    default void invalidate(UUID userId) {
    }
}