package com.jobhunter.source.domain;

public enum SourceType {
    GREENHOUSE,
    LEVER,
    GUPY,
    LINKEDIN,
    VAGAS_COM,
    WORKDAY,
    JSON_API,
    RSS,
    HTML,
    ASHBY;

    public boolean hasSiteWideJobIds() {
        return this == LINKEDIN || this == GUPY || this == VAGAS_COM;
    }
}

