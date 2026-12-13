package com.emergency.config;

import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Database connection configuration.
 * Defaults to self-contained embedded MariaDB (zero XAMPP / external server setup).
 * Override with ERS_DB_URL / ERS_DB_USER / ERS_DB_PASSWORD or config/db.properties for external MySQL/MariaDB.
 */
public record DatabaseConfig(
        boolean embedded,
        String url,
        String username,
        String password,
        String databaseName,
        Path dataDir,
        Path baseDir,
        boolean deleteOnShutdown
) {

    public static final String DEFAULT_DATABASE_NAME = "ers_control_center";

    public static DatabaseConfig embeddedDefault() {
        return embeddedAt(Paths.get("data", "mariadb"), Paths.get("data", "mariadb-bin"), false);
    }

    public static DatabaseConfig embeddedAt(Path dataDir, Path baseDir, boolean deleteOnShutdown) {
        return new DatabaseConfig(
                true,
                null,
                "root",
                "",
                DEFAULT_DATABASE_NAME,
                dataDir.toAbsolutePath(),
                baseDir.toAbsolutePath(),
                deleteOnShutdown
        );
    }

    public static DatabaseConfig external(String url, String username, String password) {
        return new DatabaseConfig(
                false,
                url.trim(),
                username.trim(),
                password == null ? "" : password,
                DEFAULT_DATABASE_NAME,
                null,
                null,
                false
        );
    }

    public DatabaseConfig withResolvedUrl(String resolvedUrl) {
        return new DatabaseConfig(
                embedded,
                resolvedUrl,
                username,
                password,
                databaseName,
                dataDir,
                baseDir,
                deleteOnShutdown
        );
    }

    public static DatabaseConfig load() {
        Properties fileProps = loadPropertiesFile();
        String mode = resolveValue("ERS_DB_MODE", fileProps, "db.mode");
        String url = resolveValue("ERS_DB_URL", fileProps, "db.url");
        String user = resolveValue("ERS_DB_USER", fileProps, "db.user");
        String password = resolveNullableValue("ERS_DB_PASSWORD", fileProps, "db.password");

        if ("embedded".equalsIgnoreCase(mode)) {
            return embeddedDefault();
        }

        if (url != null && !url.isBlank()) {
            if (user == null || user.isBlank()) {
                throw new IllegalStateException(
                        "External database URL is set, but db.user / ERS_DB_USER is missing.");
            }
            return external(url, user, password);
        }

        return embeddedDefault();
    }

    private static Properties loadPropertiesFile() {
        Properties props = new Properties();
        String explicitPath = System.getenv("ERS_DB_CONFIG");
        Path candidate = explicitPath != null && !explicitPath.isBlank()
                ? Paths.get(explicitPath.trim())
                : Paths.get("config", "db.properties");

        if (Files.isRegularFile(candidate)) {
            try (InputStream in = Files.newInputStream(candidate)) {
                props.load(in);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to read database configuration file: " + candidate, ex);
            }
        }
        return props;
    }

    private static String resolveValue(String envKey, Properties props, String propKey) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env;
        }
        String sysProp = System.getProperty(propKey);
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp;
        }
        return props.getProperty(propKey);
    }

    private static String resolveNullableValue(String envKey, Properties props, String propKey) {
        String env = System.getenv(envKey);
        if (env != null) {
            return env;
        }
        String sysProp = System.getProperty(propKey);
        if (sysProp != null) {
            return sysProp;
        }
        return props.getProperty(propKey);
    }
}
