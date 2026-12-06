package com.jobhunter.profile.application;

import java.util.UUID;

public record ProfileChangedEvent(UUID userId, int version, String reason) {
}