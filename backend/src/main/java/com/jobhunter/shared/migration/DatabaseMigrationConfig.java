package com.jobhunter.shared.migration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Migra o schema e, se pedido ({@code job-hunter.migration.h2-source}), importa os dados do H2 antigo.
 *
 * <p>Roda dentro da inicialização do Flyway: antes do JPA, dos runners e das tarefas agendadas, então nada mais
 * escreve no banco durante a cópia. Se a importação falhar, a aplicação não sobe e o destino fica sem dados.
 */
@Configuration
class DatabaseMigrationConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseMigrationConfig.class);

    @Bean
    FlywayMigrationStrategy flywayMigrationStrategy(
            @Value("${job-hunter.migration.h2-source:}") String h2Source,
            @Value("${job-hunter.migration.h2-username:sa}") String h2Username,
            @Value("${job-hunter.migration.h2-password:}") String h2Password,
            @Value("${job-hunter.migration.overwrite:false}") boolean overwrite) {
        return flyway -> {
            flyway.migrate();
            if (h2Source != null && !h2Source.isBlank()) {
                importFromH2(flyway, h2JdbcUrl(h2Source.trim()), h2Username, h2Password, overwrite);
            }
        };
    }

    private static void importFromH2(Flyway target, String sourceUrl, String user, String password, boolean overwrite) {
        DataSource targetDataSource = target.getConfiguration().getDataSource();
        try (Connection probe = targetDataSource.getConnection()) {
            if (!H2DataImporter.isPostgres(probe)) {
                throw new IllegalStateException(
                        "Importação do H2 configurada, mas o banco de destino não é PostgreSQL. Defina DB_URL.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Falha ao abrir o banco de destino", e);
        }

        // O H2 antigo pode estar numa versão anterior do schema: leva para a mesma versão do destino.
        Flyway source = Flyway.configure()
                .dataSource(sourceUrl, user, password)
                .locations(target.getConfiguration().getLocations())
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
        source.migrate();
        MigrationVersion sourceVersion = source.info().current().getVersion();
        MigrationVersion targetVersion = target.info().current().getVersion();
        if (!Objects.equals(sourceVersion, targetVersion)) {
            throw new IllegalStateException("Versões de schema diferentes: H2 " + sourceVersion
                    + ", PostgreSQL " + targetVersion);
        }

        log.info("Importando dados do H2 ({}) para o PostgreSQL...", sourceUrl);
        try (Connection from = DriverManager.getConnection(sourceUrl, user, password);
             Connection to = targetDataSource.getConnection()) {
            H2DataImporter.Result result = new H2DataImporter().importData(from, to, overwrite);
            if (result.imported()) {
                log.info("Importação do H2 concluída. {} Por tabela: {}", result.message(), result.rowsPerTable());
            } else {
                log.warn("{} Para substituir, use MIGRATE_OVERWRITE=true.", result.message());
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Falha ao importar os dados do H2 (nada foi gravado no destino)", e);
        }
    }

    /** Aceita uma URL JDBC ou o caminho do arquivo (com ou sem .mv.db). Nunca cria um H2 vazio por engano. */
    static String h2JdbcUrl(String source) {
        if (source.startsWith("jdbc:")) {
            return source;
        }
        String base = source.endsWith(".mv.db") ? source.substring(0, source.length() - ".mv.db".length()) : source;
        Path path = Path.of(base).toAbsolutePath().normalize();
        if (!Files.exists(Path.of(path + ".mv.db"))) {
            throw new IllegalStateException("Banco H2 não encontrado: " + path + ".mv.db");
        }
        return "jdbc:h2:file:" + path.toString().replace('\\', '/') + ";MODE=PostgreSQL;IFEXISTS=TRUE";
    }
}
