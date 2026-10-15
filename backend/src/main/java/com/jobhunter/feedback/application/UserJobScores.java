package com.jobhunter.feedback.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.job.domain.Job;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import org.springframework.stereotype.Component;

/**
 * Nota e visibilidade de uma vaga PARA UM USUÁRIO (user_job_matches / user_job_states). Vaga sem avaliação
 * materializada não passou no pré-filtro dele: sem nota e oculta.
 */
@Component
public class UserJobScores {

    public record Snapshot(Integer score, Integer devsecops, boolean visible) {
    }

    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;

    public UserJobScores(UserJobMatchRepository matches, UserJobStateRepository states) {
        this.matches = matches;
        this.states = states;
    }

    public Snapshot of(AppUser user, Job job) {
        UserJobMatch match = matches.findByUserIdAndJobId(user.getId(), job.getId()).orElse(null);
        boolean discarded = states.findByUserIdAndJobId(user.getId(), job.getId()).map(UserJobState::isDiscarded).orElse(false);
        if (match == null) {
            return new Snapshot(null, null, false);
        }
        return new Snapshot(match.getScore(), match.getDevsecopsScore(), match.isVisible() && !discarded);
    }
}