package com.jobhunter.company.application;

import com.jobhunter.company.domain.Company;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Catálogo de empresas-alvo: nomes como chegam da coleta (variações, sufixos, pontuação) → prioridade/porte. */
class CompanyClassifierTest {

    private final CompanyClassifier classifier =
            new CompanyClassifier(null, CompanyClassifier.load(new ClassPathResource(CompanyClassifier.RESOURCE)));

    private Optional<CompanyClassifier.Entry> of(String name) {
        return classifier.classify(name);
    }

    @Test
    void catalogoCarregaAsDuasListasSemDuplicatas() {
        assertThat(classifier.entries()).hasSizeGreaterThanOrEqualTo(80);
        assertThat(classifier.entries().stream().map(CompanyClassifier.Entry::name).distinct().count())
                .isEqualTo(classifier.entries().size());
    }

    @Test
    void nomesReaisDoBancoCasamComACategoriaCerta() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("Itaú Unibanco", "Itaú Unibanco"),
                Map.entry("DXC", "DXC Technology"),
                Map.entry("T-Systems do", "T-Systems"),
                Map.entry("Samsung SDS Latin America", "Samsung SDS"),
                Map.entry("MB | Mercado Bitcoin", "Mercado Bitcoin"),
                Map.entry("Nava | Tech for Business", "Nava"),
                Map.entry("Zenvia Jobs", "Zenvia"),
                Map.entry("Webmania®", "Webmania"),
                Map.entry("Stefanini IHM", "Stefanini"),
                Map.entry("PagBank (PagSeguro)", "PagBank"),
                Map.entry("XP Inc.", "XP"),
                Map.entry("ATECH – NEGÓCIOS EM TECNOLOGIAS S/A", "ATECH"),
                Map.entry("MJV Technology & Innovation", "MJV Technology & Innovation"),
                Map.entry("CI&T", "CI&T"),
                Map.entry("Grupo Boticário", "Grupo Boticário"),
                Map.entry("Viceri SEIDOR", "Viceri SEIDOR"),
                Map.entry("SulAmérica", "SulAmérica"),
                Map.entry("BBChain Blockchain & Digital Assets", "BBChain"));
        expected.forEach((dbName, catalogName) ->
                assertThat(of(dbName)).as(dbName).map(CompanyClassifier.Entry::name).contains(catalogName));
    }

    @Test
    void grandePorteEhPrioridadeAltaEMedioPorteEhMedia() {
        assertThat(of("Santander")).get().satisfies(e -> {
            assertThat(e.tier()).isEqualTo(CompanyClassifier.Tier.ALTA);
            assertThat(e.size()).isEqualTo(CompanyClassifier.Size.GRANDE);
            assertThat(e.segment()).isEqualTo("Banco");
        });
        assertThat(of("F1RST")).get().satisfies(e -> {
            assertThat(e.tier()).isEqualTo(CompanyClassifier.Tier.MEDIA);
            assertThat(e.size()).isEqualTo(CompanyClassifier.Size.MEDIO);
            assertThat(e.segment()).isEqualTo("Tecnologia financeira");
        });
    }

    @Test
    void naoCasaPedacoDePalavraNemEmpresaForaDoCatalogo() {
        assertThat(of("Stoque")).isEmpty();          // não é "Stone"
        assertThat(of("Evoluservices")).isEmpty();
        assertThat(of("XPTO Sistemas")).isEmpty();   // não é "XP"
        assertThat(of("Empresa Confidencial")).isEmpty();
        assertThat(of("")).isEmpty();
        assertThat(of(null)).isEmpty();
    }

    @Test
    void aplicaPrioridadePorteESegmentoEDesfazQuandoSaiDoCatalogo() {
        Company itau = new Company("Itaú Unibanco", "itau-unibanco", "DISCOVERED", 3, null);
        assertThat(classifier.apply(itau)).isTrue();
        assertThat(itau.getPriority()).isEqualTo(1);
        assertThat(itau.getSizeTier()).isEqualTo("GRANDE");
        assertThat(itau.getSegment()).isEqualTo("Banco");
        assertThat(classifier.apply(itau)).isFalse(); // idempotente

        Company qi = new Company("QI Tech", "qi-tech", "DISCOVERED", 3, null);
        classifier.apply(qi);
        assertThat(qi.getPriority()).isEqualTo(2);
        assertThat(CompanyClassifier.describe(qi)).isEqualTo("médio porte · Fintech · prioridade média");

        // Classificada antes e removida do catálogo: volta ao padrão
        Company removida = new Company("Empresa Removida", "empresa-removida", "DISCOVERED", 1, null);
        removida.setSizeTier("GRANDE");
        removida.setSegment("Banco");
        assertThat(classifier.apply(removida)).isTrue();
        assertThat(removida.getPriority()).isEqualTo(3);
        assertThat(removida.getSizeTier()).isNull();

        // Fora do catálogo e nunca classificada (ex.: Nubank do seed, prioridade 1): não mexe
        Company nubank = new Company("Nubank", "nubank", "FINTECH", 1, null);
        assertThat(classifier.apply(nubank)).isFalse();
        assertThat(nubank.getPriority()).isEqualTo(1);

        // Agregadores nunca são classificados
        Company agregador = new Company("InfoJobs (busca)", "infojobs-busca", "AGGREGATOR", 2, null);
        assertThat(classifier.apply(agregador)).isFalse();
    }
}

