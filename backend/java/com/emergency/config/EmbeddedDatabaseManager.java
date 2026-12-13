package com.emergency.config;

import ch.vorburger.exec.ManagedProcessException;
import ch.vorburger.mariadb4j.DB;
import ch.vorburger.mariadb4j.DBConfigurationBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages the self-contained embedded MariaDB server lifecycle, first-boot schema/seed
 * provisioning, and graceful shutdown so the application runs without XAMPP.
 */
public final class EmbeddedDatabaseManager implements AutoCloseable {

    private final DB embeddedDb;
    private final DatabaseConfig resolvedConfig;
    private final Path pidFile;
    private volatile boolean stopped;

    private EmbeddedDatabaseManager(DB embeddedDb, DatabaseConfig resolvedConfig, Path pidFile) {
        this.embeddedDb = embeddedDb;
        this.resolvedConfig = resolvedConfig;
        this.pidFile = pidFile;
    }

    public static EmbeddedDatabaseManager startIfNeeded(DatabaseConfig config) {
        if (!config.embedded()) {
            return new EmbeddedDatabaseManager(null, config, null);
        }

        try {
            if (!config.deleteOnShutdown()) {
                String tmpPrefix = System.getProperty("java.io.tmpdir");
                if (tmpPrefix != null
                        && config.dataDir().normalize().startsWith(Path.of(tmpPrefix).normalize())) {
                    throw new IllegalArgumentException(
                            "Persistent embedded data directory must not reside inside system temp dir: "
                            + config.dataDir());
                }
            }

            Files.createDirectories(config.dataDir());
            Files.createDirectories(config.baseDir());
            Path pidFile = config.dataDir().resolve("ers-server.pid");
            if (Files.isRegularFile(pidFile)) {
                String pid = Files.readString(pidFile).trim();
                if (pid.matches("[0-9]+") && ProcessHandle.of(Long.parseLong(pid)).isPresent()) {
                    throw new IllegalStateException("ERS is already running. Close the other instance first.");
                }
            }

            DBConfigurationBuilder builder = DBConfigurationBuilder.newBuilder();
            builder.addArg("--pid-file=" + pidFile);
            builder.setPort(0); // Ephemeral free localhost port; never conflicts with port 3306.
            builder.setDataDir(config.dataDir().toFile());
            builder.setBaseDir(config.baseDir().toFile());
            builder.setDeletingTemporaryBaseAndDataDirsOnShutdown(config.deleteOnShutdown());
            builder.addArg("--bind-address=127.0.0.1");
            builder.addArg("--character-set-server=utf8mb4");
            builder.addArg("--collation-server=utf8mb4_unicode_ci");

            DB db = DB.newEmbeddedDB(builder.build());
            db.start();

            int port = db.getConfiguration().getPort();

            String rootServerUrl = "jdbc:mariadb://127.0.0.1:" + port + "/";
            String dbUrl = "jdbc:mariadb://127.0.0.1:" + port + "/" + config.databaseName();


            EmbeddedDatabaseManager manager = new EmbeddedDatabaseManager(
                    db, config.withResolvedUrl(dbUrl), pidFile);
            try {
                bootstrapSchemaAndSeed(rootServerUrl, dbUrl, config);
            } catch (SQLException | IOException e) {
                manager.close();
                throw e;
            }
            Runtime.getRuntime().addShutdownHook(new Thread(manager::close, "ers-embedded-db-shutdown"));
            return manager;
        } catch (SQLException | IOException ex) {
            throw new IllegalStateException("Failed to start embedded MariaDB database: " + ex.getMessage(), ex);
        }
    }

    private static void bootstrapSchemaAndSeed(String rootServerUrl, String dbUrl, DatabaseConfig config)
            throws SQLException, IOException {
        try (Connection rootConn = DriverManager.getConnection(rootServerUrl, config.username(), config.password());
             Statement stmt = rootConn.createStatement()) {
            stmt.execute("CREATE DATABASE IF NOT EXISTS `" + config.databaseName()
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }

        try (Connection dbConn = DriverManager.getConnection(dbUrl, config.username(), config.password())) {
            Path dbFolder = Paths.get("backend", "database", "sql");
            boolean schemaAlreadyExists = tableExists(dbConn, config.databaseName(), "roles");
            if (!schemaAlreadyExists) {
                SqlScriptRunner.executeClasspathOrFile(dbConn, "/database/schema.sql", dbFolder.resolve("schema.sql"));
                SqlScriptRunner.executeClasspathOrFile(dbConn, "/database/indexes.sql", dbFolder.resolve("indexes.sql"));
                SqlScriptRunner.executeClasspathOrFile(dbConn, "/database/sample-data.sql", dbFolder.resolve("sample-data.sql"));
                SqlScriptRunner.executeClasspathOrFile(
                        dbConn, "/database/seed-road-network.sql", dbFolder.resolve("seed-road-network.sql"));
            } else if (!tableExists(dbConn, config.databaseName(), "road_nodes")) {
                upgradeLegacyRoutingSchema(dbConn, config.databaseName(), dbFolder);
            }
            if (!tableExists(dbConn, config.databaseName(), "user_preferences")) {
                ensureUserPreferencesTable(dbConn);
            }
        }
    }

    private static void ensureUserPreferencesTable(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS user_preferences (
                        user_id BIGINT PRIMARY KEY,
                        theme_name ENUM('SOFT_TEAL', 'DEEP_OCEAN', 'SAGE_MIST') NOT NULL DEFAULT 'SOFT_TEAL',
                        sidebar_collapsed BOOLEAN NOT NULL DEFAULT FALSE,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        CONSTRAINT fk_user_prefs_user FOREIGN KEY (user_id) REFERENCES users (user_id)
                            ON UPDATE RESTRICT ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);
        }
    }

    private static void upgradeLegacyRoutingSchema(Connection conn, String schemaName, Path dbFolder)
            throws SQLException, IOException {
        SqlScriptRunner.executeClasspathOrFile(conn, "/database/schema.sql", dbFolder.resolve("schema.sql"));
        try (Statement stmt = conn.createStatement()) {
            if (!columnExists(conn, schemaName, "ambulances", "base_node_id")) {
                stmt.execute("ALTER TABLE ambulances ADD COLUMN base_node_id BIGINT NULL AFTER assigned_personnel_id");
                stmt.execute("""
                        ALTER TABLE ambulances ADD CONSTRAINT fk_ambulances_base_node
                        FOREIGN KEY (base_node_id) REFERENCES road_nodes (node_id)
                        ON UPDATE RESTRICT ON DELETE SET NULL
                        """);
                stmt.execute("CREATE INDEX idx_ambulances_base_node ON ambulances (base_node_id)");
            }
            if (!columnExists(conn, schemaName, "emergency_cases", "nearest_node_id")) {
                stmt.execute("ALTER TABLE emergency_cases ADD COLUMN nearest_node_id BIGINT NULL AFTER landmark");
                stmt.execute("""
                        ALTER TABLE emergency_cases ADD CONSTRAINT fk_cases_nearest_node
                        FOREIGN KEY (nearest_node_id) REFERENCES road_nodes (node_id)
                        ON UPDATE RESTRICT ON DELETE SET NULL
                        """);
                stmt.execute("CREATE INDEX idx_cases_nearest_node ON emergency_cases (nearest_node_id)");
            }
            createIndexIfMissing(conn, stmt, schemaName, "road_nodes", "idx_road_nodes_zone_type",
                    "CREATE INDEX idx_road_nodes_zone_type ON road_nodes (operational_zone, node_type)");
            createIndexIfMissing(conn, stmt, schemaName, "road_nodes", "idx_road_nodes_hospital",
                    "CREATE INDEX idx_road_nodes_hospital ON road_nodes (hospital_id)");
            createIndexIfMissing(conn, stmt, schemaName, "road_edges", "idx_road_edges_from",
                    "CREATE INDEX idx_road_edges_from ON road_edges (from_node_id, traffic_status)");
            createIndexIfMissing(conn, stmt, schemaName, "road_edges", "idx_road_edges_to",
                    "CREATE INDEX idx_road_edges_to ON road_edges (to_node_id, traffic_status)");
            createIndexIfMissing(conn, stmt, schemaName, "dispatch_route_steps", "idx_route_steps_node",
                    "CREATE INDEX idx_route_steps_node ON dispatch_route_steps (node_id)");
        }
        SqlScriptRunner.executeClasspathOrFile(
                conn, "/database/seed-road-network.sql", dbFolder.resolve("seed-road-network.sql"));
    }

    private static void createIndexIfMissing(
            Connection conn, Statement stmt, String schemaName, String tableName, String indexName, String ddl)
            throws SQLException {
        if (!indexExists(conn, schemaName, tableName, indexName)) {
            stmt.execute(ddl);
        }
    }

    private static boolean columnExists(Connection conn, String schemaName, String tableName, String columnName)
            throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = ? AND table_name = ? AND column_name = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, schemaName);
            ps.setString(2, tableName);
            ps.setString(3, columnName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private static boolean indexExists(Connection conn, String schemaName, String tableName, String indexName)
            throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = ? AND table_name = ? AND index_name = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, schemaName);
            ps.setString(2, tableName);
            ps.setString(3, indexName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private static boolean tableExists(Connection conn, String schemaName, String tableName) throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = ? AND table_name = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, schemaName);
            ps.setString(2, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public DatabaseConfig getResolvedConfig() { return resolvedConfig; }

    @Override
    public synchronized void close() {
        if (stopped || embeddedDb == null) {
            return;
        }
        stopped = true;
        ProcessHandle server = null;
        try {
            long pid = Long.parseLong(Files.readString(pidFile).trim());
            server = ProcessHandle.of(pid).orElse(null);
        } catch (IOException | NumberFormatException ignored) {
            // A crashed server may no longer have a PID file.
        }
        try (Connection conn = DriverManager.getConnection(
                resolvedConfig.url(), resolvedConfig.username(), resolvedConfig.password());
             Statement stmt = conn.createStatement()) {
            stmt.execute("SHUTDOWN");
        } catch (SQLException ignored) {
            // The server may close the connection during shutdown.
        }
        try {
            // Wait for the server to exit before cleaning up the managed process.
            for (int i = 0; i < 80 && server != null && server.isAlive(); i++) {
                Thread.sleep(100);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        try {
            embeddedDb.stop();
        } catch (ManagedProcessException ignored) {
            // Server already stopped.
        }
    }
}
