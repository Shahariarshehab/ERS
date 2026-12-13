package com.emergency.config;

import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Quote-aware and comment-aware SQL script executor for automated schema and seed bootstrapping.
 */
public final class SqlScriptRunner {

    private SqlScriptRunner() {
    }

    public static void executeClasspathOrFile(Connection conn, String resourcePath, Path fallbackFile)
            throws SQLException, IOException {
        String sql = readScript(resourcePath, fallbackFile);
        List<String> statements = splitStatements(sql);
        try (Statement stmt = conn.createStatement()) {
            for (String statement : statements) {
                if (!statement.isBlank()) {
                    stmt.execute(statement);
                }
            }
        }
    }

    private static String readScript(String resourcePath, Path fallbackFile) throws IOException {
        try (InputStream in = SqlScriptRunner.class.getResourceAsStream(resourcePath)) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        if (fallbackFile != null && Files.isRegularFile(fallbackFile)) {
            return Files.readString(fallbackFile, StandardCharsets.UTF_8);
        }
        throw new IOException("SQL script not found on classpath (" + resourcePath + ") or file (" + fallbackFile + ").");
    }

    public static List<String> splitStatements(String sql) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        int len = sql.length();
        for (int i = 0; i < len; i++) {
            char c = sql.charAt(i);
            char next = (i + 1 < len) ? sql.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append(c);
                }
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                }
                continue;
            }

            if (!inSingleQuote && !inDoubleQuote) {
                if (c == '-' && next == '-') {
                    inLineComment = true;
                    i++;
                    continue;
                }
                if (c == '#') {
                    inLineComment = true;
                    continue;
                }
                if (c == '/' && next == '*') {
                    inBlockComment = true;
                    i++;
                    continue;
                }
            }

            if (c == '\'' && !inDoubleQuote) {
                if (inSingleQuote && next == '\'') {
                    current.append(c).append(next);
                    i++;
                    continue;
                }
                if (inSingleQuote && i > 0 && sql.charAt(i - 1) == '\\') {
                    current.append(c);
                    continue;
                }
                inSingleQuote = !inSingleQuote;
                current.append(c);
                continue;
            }

            if (c == '"' && !inSingleQuote) {
                if (!inDoubleQuote || (i > 0 && sql.charAt(i - 1) != '\\')) {
                    inDoubleQuote = !inDoubleQuote;
                }
                current.append(c);
                continue;
            }

            if (c == ';' && !inSingleQuote && !inDoubleQuote) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }

        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }
}
