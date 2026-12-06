package com.jobhunter.preferences.application;

import java.util.UUID;

/** Configurações de vagas alteradas; {@code affectsEvaluation} = do usuário cujas regras valem na avaliação. */
public record SettingsChangedEvent(UUID userId, int version, boolean affectsEvaluation) {
}
