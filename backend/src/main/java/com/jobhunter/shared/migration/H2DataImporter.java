package com.jobhunter.shared.migration;

import java.io.IOException;
import java.io.Reader;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copia os dados de um banco (o H2 antigo) para outro (o PostgreSQL), já migrados para a mesma versão do schema.
 *
 * <p>Tudo numa transação no destino: ou copia todas as tabelas, ou nada. Tabelas em ordem de chave estrangeira,
 * só as colunas que existem nos dois lados (o H2 antigo foi criado pelo Hibernate e pode ter colunas a mais).
 * Se o destino já tem dados, não faz nada — a não ser com {@code overwrite}, que esvazia o destino antes.
 */
public class H2DataImporter {

    private static final Logger log = LoggerFactory.getLogger(H2DataImporter.class);
    private static final int BATCH = 500;
    private static final Set<String> SKIPPED = Set.of("flyway_schema_history");
    /** Tabelas que indicam que o destino já está em uso. */
    private static final List<String> DATA_MARKERS = List.of("app_users", "jobs", "companies");

    public record Result(boolean imported, Map<String, Long> rowsPerTable, String message) {}

    public Result importData(Connection source, Connection target, boolean overwrite) throws SQLException {
        Map<String, String> targetTables = tables(target);
        Map<String, String> sourceTables = tables(source);

        if (!overwrite) {
            for (String marker : DATA_MARKERS) {
                if (targetTables.containsKey(marker) && count(target, targetTables.get(marker)) > 0) {
                    return new Result(false, Map.of(),
                            "O destino já tem dados (tabela " + marker + "); importação ignorada.");
                }
            }
        }

        List<String> order = dependencyOrder(target, targetTables);
        boolean autoCommit = target.getAutoCommit();
        target.setAutoCommit(false);
        Map<String, Long> copied = new LinkedHashMap<>();
        try {
            if (overwrite) {
                for (String table : order.reversed()) {
                    try (Statement st = target.createStatement()) {
                        st.executeUpdate("DELETE FROM " + quote(target, targetTables.get(table)));
                    }
                }
            }
            for (String table : order) {
                if (!sourceTables.containsKey(table)) {
                    log.info("Tabela {} não existe no banco de origem; mantida vazia.", table);
                    continue;
                }
                long rows = copyTable(source, sourceTables.get(table), target, targetTables.get(table));
                long inTarget = count(target, targetTables.get(table));
                if (inTarget != rows) {
                    throw new SQLException("Contagem divergente em " + table + ": copiadas " + rows
                            + ", no destino " + inTarget);
                }
                copied.put(table, rows);
            }
            resetSequences(target, order, targetTables);
            target.commit();
        } catch (SQLException | RuntimeException e) {
            target.rollback();
            throw e;
        } finally {
            target.setAutoCommit(autoCommit);
        }
        long total = copied.values().stream().mapToLong(Long::longValue).sum();
        return new Result(true, copied, "Importadas " + total + " linhas em " + copied.size() + " tabelas.");
    }

    private long copyTable(Connection source, String sourceTable, Connection target, String targetTable)
            throws SQLException {
        Map<String, Column> targetColumns = columns(target, targetTable);
        Map<String, Column> sourceColumns = columns(source, sourceTable);
        List<String> shared = new ArrayList<>();
        for (String name : targetColumns.keySet()) {
            if (sourceColumns.containsKey(name)) {
                shared.add(name);
            }
        }
        if (shared.isEmpty()) {
            return 0;
        }

        StringBuilder select = new StringBuilder("SELECT ");
        StringBuilder insert = new StringBuilder("INSERT INTO ").append(quote(target, targetTable)).append(" (");
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < shared.size(); i++) {
            String sep = i == 0 ? "" : ", ";
            select.append(sep).append(quote(source, sourceColumns.get(shared.get(i)).name()));
            insert.append(sep).append(quote(target, targetColumns.get(shared.get(i)).name()));
            marks.append(sep).append('?');
        }
        select.append(" FROM ").append(quote(source, sourceTable));
        insert.append(") VALUES (").append(marks).append(')');

        long rows = 0;
        try (Statement read = source.createStatement();
             ResultSet rs = read.executeQuery(select.toString());
             PreparedStatement write = target.prepareStatement(insert.toString())) {
            while (rs.next()) {
                for (int i = 0; i < shared.size(); i++) {
                    Column column = targetColumns.get(shared.get(i));
                    Object value = convert(rs.getObject(i + 1), column);
                    if (value == null) {
                        write.setNull(i + 1, column.sqlType());
                    } else if (column.sqlType() == Types.OTHER) {
                        write.setObject(i + 1, value, Types.OTHER);
                    } else {
                        write.setObject(i + 1, value);
                    }
                }
                write.addBatch();
                if (++rows % BATCH == 0) {
                    write.executeBatch();
                }
            }
            write.executeBatch();
        }
        log.info("Tabela {}: {} linhas copiadas.", targetTable, rows);
        return rows;
    }

    private static Object convert(Object value, Column column) throws SQLException {
        if (value == null) {
            return null;
        }
        if (value instanceof Clob clob) {
            value = readClob(clob);
        } else if (value instanceof Blob blob) {
            value = blob.getBytes(1, (int) blob.length());
        }
        if (value instanceof String text) {
            // O PostgreSQL não aceita o caractere NUL em texto; vagas raspadas às vezes trazem.
            String clean = text.indexOf('\0') >= 0 ? text.replace("\0", "") : text;
            if ("uuid".equalsIgnoreCase(column.typeName())) {
                return UUID.fromString(clean);
            }
            return clean;
        }
        return value;
    }

    private static String readClob(Clob clob) throws SQLException {
        try (Reader reader = clob.getCharacterStream()) {
            StringBuilder out = new StringBuilder();
            char[] buffer = new char[8192];
            int n;
            while ((n = reader.read(buffer)) != -1) {
                out.append(buffer, 0, n);
            }
            return out.toString();
        } catch (IOException e) {
            throw new SQLException("Falha ao ler CLOB", e);
        }
    }

    /** Ajusta sequências (colunas serial/identity) para depois do maior valor copiado. Só PostgreSQL. */
    private static void resetSequences(Connection target, List<String> order, Map<String, String> tables)
            throws SQLException {
        if (!isPostgres(target)) {
            return;
        }
        for (String table : order) {
            String actual = tables.get(table);
            List<String> sequenced = new ArrayList<>();
            try (PreparedStatement ps = target.prepareStatement("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = current_schema() AND table_name = ?
                      AND (column_default LIKE 'nextval(%' OR is_identity = 'YES')""")) {
                ps.setString(1, actual);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        sequenced.add(rs.getString(1));
                    }
                }
            }
            for (String column : sequenced) {
                try (PreparedStatement set = target.prepareStatement(
                        "SELECT setval(pg_get_serial_sequence(?, ?), COALESCE((SELECT MAX("
                                + quote(target, column) + ") FROM " + quote(target, actual) + "), 0) + 1, false)")) {
                    set.setString(1, quote(target, actual));
                    set.setString(2, column);
                    set.execute();
                }
            }
        }
    }

    /** Ordena as tabelas para que as referenciadas por chave estrangeira venham antes. */
    private static List<String> dependencyOrder(Connection connection, Map<String, String> tables) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        Map<String, Set<String>> dependsOn = new LinkedHashMap<>();
        for (Map.Entry<String, String> table : tables.entrySet()) {
            Set<String> deps = new LinkedHashSet<>();
            try (ResultSet rs = meta.getImportedKeys(connection.getCatalog(), connection.getSchema(), table.getValue())) {
                while (rs.next()) {
                    String referenced = rs.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT);
                    if (!referenced.equals(table.getKey()) && tables.containsKey(referenced)) {
                        deps.add(referenced);
                    }
                }
            }
            dependsOn.put(table.getKey(), deps);
        }
        List<String> order = new ArrayList<>();
        Set<String> visiting = new LinkedHashSet<>();
        for (String table : dependsOn.keySet()) {
            visit(table, dependsOn, order, visiting);
        }
        return order;
    }

    private static void visit(String table, Map<String, Set<String>> dependsOn, List<String> order, Set<String> visiting) {
        if (order.contains(table)) {
            return;
        }
        if (!visiting.add(table)) {
            throw new IllegalStateException("Ciclo de chaves estrangeiras envolvendo " + table);
        }
        for (String dep : dependsOn.get(table)) {
            visit(dep, dependsOn, order, visiting);
        }
        visiting.remove(table);
        order.add(table);
    }

    /** Tabelas do schema atual: nome em minúsculas → nome real. */
    private static Map<String, String> tables(Connection connection) throws SQLException {
        Map<String, String> result = new LinkedHashMap<>();
        try (ResultSet rs = connection.getMetaData()
                .getTables(connection.getCatalog(), connection.getSchema(), "%", new String[] {"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                String key = name.toLowerCase(Locale.ROOT);
                if (!SKIPPED.contains(key)) {
                    result.put(key, name);
                }
            }
        }
        return result;
    }

    private record Column(String name, int sqlType, String typeName) {}

    private static Map<String, Column> columns(Connection connection, String table) throws SQLException {
        Map<String, Column> result = new LinkedHashMap<>();
        DatabaseMetaData meta = connection.getMetaData();
        // Nome de tabela aqui é padrão LIKE: "_" casaria com qualquer caractere.
        String escape = meta.getSearchStringEscape();
        String pattern = table.replace(escape, escape + escape).replace("_", escape + "_").replace("%", escape + "%");
        try (ResultSet rs = meta.getColumns(connection.getCatalog(), connection.getSchema(), pattern, "%")) {
            while (rs.next()) {
                String name = rs.getString("COLUMN_NAME");
                result.put(name.toLowerCase(Locale.ROOT),
                        new Column(name, rs.getInt("DATA_TYPE"), rs.getString("TYPE_NAME")));
            }
        }
        return result;
    }

    private static long count(Connection connection, String table) throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + quote(connection, table))) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String quote(Connection connection, String identifier) throws SQLException {
        String q = connection.getMetaData().getIdentifierQuoteString();
        return q + identifier.replace(q, q + q) + q;
    }

    static boolean isPostgres(Connection connection) throws SQLException {
        return connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgres");
    }
}
