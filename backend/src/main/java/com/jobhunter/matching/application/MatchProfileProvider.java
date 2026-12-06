package com.jobhunter.matching.application;

import java.util.UUID;

public interface MatchProfileProvider {
    MatchProfile current();

    MatchProfile forUser(UUID userId);

    default void invalidate(UUID userId) {
    }
}