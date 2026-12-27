package com.jobhunter.profile.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.matching.application.MatchProfileProperties;
import com.jobhunter.profile.domain.CandidateProfile;
import com.jobhunter.profile.domain.DataOrigin;
import com.jobhunter.profile.domain.Skill;
import com.jobhunter.profile.domain.SkillProficiency;
import com.jobhunter.profile.infrastructure.CandidateProfileRepository;
import com.jobhunter.profile.infrastructure.SkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@Order(1)
public class ProfileSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(ProfileSeeder.class);

    private static final List<String> EXPERIENCED = List.of(
            "Java", "Spring Boot", "Spring", "REST", "TypeScript", "Node.js", "React",
            "Selenium", "Cucumber", "Appium", "Linux", "Windows Server", "GitHub Actions", "CI/CD",
            "Docker", "GHCR", "VPN", "Networking", "SQL", "PostgreSQL");

    private final CandidateProfileRepository profiles;
    private final SkillRepository skills;
    private final MatchProfileProperties defaults;
    private final AccountService accounts;

    public ProfileSeeder(CandidateProfileRepository profiles, SkillRepository skills, MatchProfileProperties defaults,
                         AccountService accounts) {
        this.profiles = profiles;
        this.skills = skills;
        this.defaults = defaults;
        this.accounts = accounts;
    }

    @Override
    @Transactional
    public void run(String... args) {
        UUID ownerId = accounts.owner().getId();
        profiles.findAll().stream().filter(p -> p.getUserId() == null).forEach(p -> {
            p.setUserId(ownerId);
            profiles.save(p);
        });
        if (profiles.findFirstByUserIdOrderByCreatedAtAsc(ownerId).isPresent()) {
            return;
        }
        CandidateProfile profile = new CandidateProfile(null);
        profile.setUserId(ownerId);
        profile.setHeadline("Profissional de tecnologia em transição para DevSecOps");
        profile.setCareerGoal("Construir carreira em DevSecOps: DevOps, Cloud, segurança de aplicações, "
                + "automação de infraestrutura, CI/CD e observabilidade.");
        profile.setTargetRoles(defaults.desiredRoles());
        profile.setPreferredLocations(defaults.desiredLocations());
        profile.setAcceptedWorkModes("REMOTE,HYBRID,ONSITE");
        profiles.save(profile);

        Set<String> seen = new HashSet<>();
        for (String name : EXPERIENCED) {
            if (seen.add(CandidateProfileService.skillKey(name))) {
                skills.save(new Skill(profile.getId(), name, SkillProficiency.EXPERIENCED, DataOrigin.SEED));
            }
        }
        for (String name : defaults.desiredTechnologies()) {
            if (seen.add(CandidateProfileService.skillKey(name))) {
                skills.save(new Skill(profile.getId(), name, SkillProficiency.FAMILIAR, DataOrigin.SEED));
            }
        }
        log.info("Perfil inicial criado com {} skills. Revise-o na tela Perfil.", seen.size());
    }
}
