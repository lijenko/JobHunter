package com.jobhunter.shared.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class H2DataImporterTest {

    private Connection source;
    private Connection target;
    private final UUID userId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();

    @BeforeEach
    void setUp() throws SQLException {
        String suffix = UUID.randomUUID().toString();
        source = migrated("jdbc:h2:mem:src-" + suffix + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        target = migrated("jdbc:h2:mem:dst-" + suffix + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");

        UUID companyId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        try (Statement st = source.createStatement()) {
            // Coluna que só existe no H2 antigo (criada pelo Hibernate): deve ser ignorada.
            st.execute("ALTER TABLE jobs ADD COLUMN legacy_only VARCHAR(10) DEFAULT 'x'");
        }
        exec(source, "INSERT INTO companies (id, name, slug, priority, active, created_at, updated_at) VALUES (?,?,?,?,?,?,?)",
                companyId, "Nubank", "nubank", 1, true, now, now);
        exec(source, "INSERT INTO app_users (id, email, role, created_at) VALUES (?,?,?,?)",
                userId, "dono@exemplo.com", "OWNER", now);
        exec(source, """
                INSERT INTO jobs (id, company_id, source_id, title, description, apply_url, first_seen_at, last_seen_at,
                                  status, identity_hash, content_hash, favorite, notified)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                jobId, companyId, UUID.randomUUID(), "DevOps Engineer", "texto com \0 NUL", "https://x/apply",
                now, now, "OPEN", "h1", "c1", false, false);
        exec(source, """
                INSERT INTO user_job_matches (user_id, job_id, score, visible, urgent, profile_version,
                                              settings_version, scoring_version, calculated_at)
                VALUES (?,?,?,?,?,?,?,?,?)""",
                userId, jobId, 82, true, false, 1, 1, "v1", now);
    }

    @AfterEach
    void tearDown() throws SQLException {
        source.close();
        target.close();
    }

    @Test
    void copiaTodasAsTabelasEmOrdemDeChaveEstrangeira() throws SQLException {
        H2DataImporter.Result result = new H2DataImporter().importData(source, target, false);

        assertThat(result.imported()).isTrue();
        assertThat(result.rowsPerTable()).containsEntry("jobs", 1L).containsEntry("user_job_matches", 1L)
                .containsEntry("app_users", 1L).containsEntry("companies", 1L);
        assertThat(result.rowsPerTable().keySet()).doesNotContain("flyway_schema_history");
        assertThat(single(target, "SELECT score FROM user_job_matches WHERE job_id = '" + jobId + "'")).isEqualTo("82");
        assertThat(single(target, "SELECT description FROM jobs")).isEqualTo("texto com  NUL");
    }

    @Test
    void naoImportaDeNovoSeODestinoJaTemDados() throws SQLException {
        new H2DataImporter().importData(source, target, false);

        H2DataImporter.Result again = new H2DataImporter().importData(source, target, false);

        assertThat(again.imported()).isFalse();
        assertThat(again.message()).contains("já tem dados");
        assertThat(single(target, "SELECT COUNT(*) FROM jobs")).isEqualTo("1");
    }

    @Test
    void overwriteSubstituiOsDadosDoDestino() throws SQLException {
        new H2DataImporter().importData(source, target, false);
        exec(target, "INSERT INTO app_users (id, email, role, created_at) VALUES (?,?,?,?)",
                UUID.randomUUID(), "criado-no-destino@exemplo.com", "USER", OffsetDateTime.now());

        H2DataImporter.Result result = new H2DataImporter().importData(source, target, true);

        assertThat(result.imported()).isTrue();
        assertThat(single(target, "SELECT COUNT(*) FROM app_users")).isEqualTo("1");
        assertThat(single(target, "SELECT email FROM app_users")).isEqualTo("dono@exemplo.com");
    }

    @Test
    void falhaNoMeioNaoDeixaDadosParciais() throws SQLException {
        try (Statement st = target.createStatement()) {
            // Força erro só na última tabela da cadeia (user_job_matches depende de jobs e app_users).
            st.execute("ALTER TABLE user_job_matches ADD CONSTRAINT ck_teste CHECK (score < 50)");
        }

        assertThatThrownBy(() -> new H2DataImporter().importData(source, target, false))
                .isInstanceOf(SQLException.class);

        assertThat(single(target, "SELECT COUNT(*) FROM jobs")).isEqualTo("0");
        assertThat(single(target, "SELECT COUNT(*) FROM app_users")).isEqualTo("0");
    }

    @Test
    void caminhoInexistenteNaoCriaBancoVazio(@TempDir Path dir) {
        assertThatThrownBy(() -> DatabaseMigrationConfig.h2JdbcUrl(dir.resolve("nao-existe").toString()))
                .hasMessageContaining("não encontrado");
        assertThat(DatabaseMigrationConfig.h2JdbcUrl("jdbc:h2:mem:x")).isEqualTo("jdbc:h2:mem:x");
    }

    private static Connection migrated(String url) throws SQLException {
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration").load().migrate();
        return DriverManager.getConnection(url, "sa", "");
    }

    private static void exec(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    private static String single(Connection connection, String sql) throws SQLException {
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
