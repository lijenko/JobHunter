package com.jobhunter.feedback.application;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.job.domain.Job;
import org.springframework.stereotype.Component;

/**
 * Nota e visibilidade de uma vaga PARA UM USUÁRIO. Ponto único de leitura usado pelo feedback e pelas
 * métricas, para que a troca do modelo global (colunas em jobs) pelo modelo por usuário não mude quem consome.
 */
@Component
public class UserJobScores {

    public record Snapshot(Integer score, Integer devsecops, boolean visible) {
    }

    public Snapshot of(AppUser user, Job job) {
        return new Snapshot(job.getMatchScore(), job.getDevsecopsScore(), !job.isArchived() && !job.isDiscarded());
    }
}
