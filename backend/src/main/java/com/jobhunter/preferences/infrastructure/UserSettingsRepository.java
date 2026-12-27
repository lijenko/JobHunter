package com.jobhunter.preferences.infrastructure;

import com.jobhunter.preferences.domain.UserSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSettingsRepository extends JpaRepository<UserSettings, UUID> {
    Optional<UserSettings> findByUserId(UUID userId);

    List<UserSettings> findByDigestEnabledTrueAndDigestHour(int digestHour);
}
