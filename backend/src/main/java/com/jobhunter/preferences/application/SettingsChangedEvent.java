package com.jobhunter.preferences.application;

import java.util.UUID;

public record SettingsChangedEvent(UUID userId, int version, boolean affectsEvaluation) {
}
