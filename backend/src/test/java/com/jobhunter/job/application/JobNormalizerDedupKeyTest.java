package com.jobhunter.job.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Chave de deduplicação: o código de referência do anúncio não distingue vagas; nível, ano e cidade sim. */
class JobNormalizerDedupKeyTest {

    private final JobNormalizer normalizer = new JobNormalizer();

    private void same(String a, String b) {
        assertThat(normalizer.dedupKey(a)).as("'%s' e '%s' são a mesma vaga", a, b).isEqualTo(normalizer.dedupKey(b));
    }

    private void different(String a, String b) {
        assertThat(normalizer.dedupKey(a)).as("'%s' e '%s' são vagas diferentes", a, b).isNotEqualTo(normalizer.dedupKey(b));
    }

    @Test
    void codigoDeReferenciaDoAnuncioNaoDistingueVagas() {
        // Casos reais encontrados no banco em 24/11/2026
        same("Engenheiro de Software .NET - Trabalho Remoto | REF#308181",
                "Engenheiro de Software .NET - Trabalho Remoto | REF#309348");
        same("SDET (Junior/Mid) - Remote Work | REF#301101", "SDET (Junior/Mid) - Remote Work | REF#306445");
        same("8385 - Tech Lead .NET", "8390 - Tech Lead .NET");
        same("22408-Arquiteto Devops", "22544-Arquiteto Devops");
        same("12888087 - Desenvolvedor Full Stack Pleno", "12888219 - Desenvolvedor Full Stack Pleno");
        same("Software Quality Analyst II - 12049", "Software Quality Analyst II - 12062");
        same("8472 - Analista de QA Júnior", "Analista de QA Junior");
    }

    @Test
    void nivelAnoCidadeETecnologiaContinuamDistinguindo() {
        different("IT Developer I - Full Stack", "IT Developer II - Full Stack");
        different("Espec Clientes B1 I", "Espec Clientes B2 I");
        different("Programa de Trainee - 2026", "Programa de Trainee - 2027");
        different("2026 - Programa de Trainee", "2027 - Programa de Trainee");
        different("Desenvolvedor Java Junior | REF#309829", "Desenvolvedor Python Junior | REF#309830");
        different("03104/2026 - Docente Trainee - Maker (Indaial)", "03098/2026 - Docente Trainee - Maker (Blumenau)");
        different("Desenvolvedor Java - Squad 12", "Desenvolvedor Java - Squad 14");
        // Código de loja com 3 dígitos no fim não é tratado como referência
        different("AUXILIAR ADM APRENDIZ - 0292 - 060210 - 100", "AUXILIAR ADM APRENDIZ - 1542 - 060210 - 100");
    }

    @Test
    void tituloQueESoUmCodigoNaoViraChaveVazia() {
        assertThat(normalizer.dedupKey("REF#308181")).isNotEmpty();
        assertThat(normalizer.dedupKey(null)).isEmpty();
    }

    @Test
    void vagaRemotaAnunciadaEmVariasCidadesEOMesmoLugar() {
        // Caso real: a mesma vaga remota da BairesDev publicada com três locais
        String title = "Desenvolvedor de Software Junior - Trabalho Remoto | REF#309100";
        assertThat(normalizer.samePlace(title, "São Paulo, SP", title, "Rio de Janeiro e Região")).isTrue();
        assertThat(normalizer.placeKey(title, "São Paulo, SP")).isEqualTo(normalizer.placeKey(title, "Brasil"));
        assertThat(normalizer.samePlace("AWS Cloud Engineer - Remote Work", "Curitiba, PR",
                "AWS Cloud Engineer - Remote Work", "São Paulo, SP")).isTrue();
        // Remoto informado no local (Gupy)
        assertThat(normalizer.samePlace("Analista de Dados", "Campinas, São Paulo — Remoto",
                "Analista de Dados", "Recife, Pernambuco — Remoto")).isTrue();
    }

    @Test
    void vagaPresencialEmCidadesDiferentesContinuaSendoOutraVaga() {
        assertThat(normalizer.samePlace("Desenvolvedor Júnior", "São Paulo, SP", "Desenvolvedor Júnior", "Rio de Janeiro, RJ")).isFalse();
        assertThat(normalizer.placeKey("Desenvolvedor Júnior", "São Paulo, SP"))
                .isNotEqualTo(normalizer.placeKey("Desenvolvedor Júnior", "Rio de Janeiro, RJ"));
        // Só um dos anúncios é remoto: não é o mesmo lugar
        assertThat(normalizer.samePlace("Arquiteto Devops", "Campinas, São Paulo — Presencial",
                "Arquiteto Devops", "Curitiba — Remoto")).isFalse();
        // Cidade não informada continua casando com qualquer cidade
        assertThat(normalizer.samePlace("Desenvolvedor Júnior", "Brasil", "Desenvolvedor Júnior", "São Paulo, SP")).isTrue();
    }

    @Test
    void mesmaCidadeEscritaDeFormasDiferentesEntreFontes() {
        // Casos reais: LinkedIn usa "X e Região"; Gupy "Cidade, Estado — Modalidade"; Vagas.com "Cidade / UF …"
        assertThat(normalizer.sameCityOrUnknown("Porto Alegre e Região", "Porto Alegre, Rio Grande do Sul — Presencial")).isTrue();
        assertThat(normalizer.cityKey("Porto Alegre e Região")).isEqualTo("porto alegre");
        assertThat(normalizer.cityKey("Greater São Paulo Area")).isEqualTo("sao paulo");
        assertThat(normalizer.cityKey("Rio de Janeiro / RJ A empresa aceita candidaturas de Rio de Janeiro"))
                .isEqualTo("rio de janeiro");
        assertThat(normalizer.sameCityOrUnknown("Curitiba e Região", "São Paulo e Região")).isFalse();
    }

    @Test
    void remotoNoNomeDoCargoNaoEModalidade() {
        assertThat(normalizer.samePlace("Analista de Suporte Remoto N1", "Recife, PE",
                "Analista de Suporte Remoto N1", "São Paulo, SP")).isFalse();
        assertThat(normalizer.remoteByTitleOrLocation("Engenheiro de Sensoriamento Remoto", "São José dos Campos, SP")).isFalse();
        assertThat(normalizer.remoteByTitleOrLocation("Analista de Acesso Remoto", "São Paulo, SP")).isFalse();
        // Marca de modalidade isolada entre separadores, entre parênteses ou explícita
        assertThat(normalizer.remoteByTitleOrLocation("Desenvolvedor Junior Node.js - Remoto | REF#309814", "Rio de Janeiro e Região")).isTrue();
        assertThat(normalizer.remoteByTitleOrLocation("Desenvolvedor Júnior (Remoto)", "Curitiba, PR")).isTrue();
        assertThat(normalizer.remoteByTitleOrLocation("Desenvolvedor Júnior (home office)", null)).isTrue();
        assertThat(normalizer.remoteByTitleOrLocation("Desenvolvedor Júnior", "São Paulo — Híbrido")).isFalse();
    }
}

