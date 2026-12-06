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

    /**
     * O id externo da vaga vale para o SITE inteiro (não só para uma busca ou um quadro): a mesma vaga aparece
     * com o mesmo id em várias buscas. Nos ATS por empresa (Workday, Greenhouse, Lever) o id só é único dentro
     * da empresa.
     */
    public boolean hasSiteWideJobIds() {
        return this == LINKEDIN || this == GUPY || this == VAGAS_COM;
    }
}

