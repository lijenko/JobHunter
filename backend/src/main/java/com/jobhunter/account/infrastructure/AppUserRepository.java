package com.jobhunter.account.infrastructure;

import com.jobhunter.account.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findFirstByRoleOrderByCreatedAtAsc(AppUser.Role role);

    Optional<AppUser> findByGoogleSubject(String googleSubject);

    java.util.List<AppUser> findByEnabledTrueOrderByCreatedAtAsc();
}
