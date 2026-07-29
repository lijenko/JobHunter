package com.jobhunter.collection.application;

import com.jobhunter.source.domain.JobSource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Factory Pattern: seleciona o coletor correto para cada fonte.
 */
@Component
public class CollectorFactory {

    private final List<JobCollector> collectors;

    public CollectorFactory(List<JobCollector> collectors) {
        this.collectors = collectors;
    }

    public Optional<JobCollector> getCollector(JobSource source) {
        return collectors.stream()
                .filter(c -> c.supports(source))
                .findFirst();
    }
}

