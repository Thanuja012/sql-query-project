package com.project.backend;

import org.springframework.stereotype.Service;
import java.sql.*;
import java.util.*;

@Service
public class DatabaseManager {
    private String jdbcUrl;
    private String username;
    private String password;

    public Map<String, List<String>> connectAndGetSchema(String host, String port, String dbName, String user, String pass) throws SQLException {
        this.jdbcUrl = "jdbc:mysql://" + host + ":" + port + "/" + dbName + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        this.username = user;
        this.password = pass;

        Map<String, List<String>> schema = new LinkedHashMap<>();
        try (Connection conn = getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet tables = meta.getTables(dbName, null, "%", new String[]{"TABLE"})) {
                while (tables.next()) {
                    String tableName = tables.getString("TABLE_NAME");
                    List<String> columns = new ArrayList<>();
                    try (ResultSet cols = meta.getColumns(dbName, null, tableName, "%")) {
                        while (cols.next()) {
                            columns.add(cols.getString("COLUMN_NAME") + " (" + cols.getString("TYPE_NAME") + ")");
                        }
                    }
                    schema.put(tableName, columns);
                }
            }
        }
        return schema;
    }

    public Connection getConnection() throws SQLException {
        if (jdbcUrl == null) {
            throw new SQLException("Database not connected yet. Please connect from the top bar first.");
        }
        return DriverManager.getConnection(jdbcUrl, username, password);
    }

    public String getSchemaAsPromptString() throws SQLException {
        Map<String, List<String>> schema = new LinkedHashMap<>();
        try (Connection conn = getConnection()) {
            String catalog = conn.getCatalog();
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet tables = meta.getTables(catalog, null, "%", new String[]{"TABLE"})) {
                while (tables.next()) {
                    String t = tables.getString("TABLE_NAME");
                    List<String> cols = new ArrayList<>();
                    try (ResultSet c = meta.getColumns(catalog, null, t, "%")) {
                        while (c.next()) {
                            cols.add(c.getString("COLUMN_NAME") + " " + c.getString("TYPE_NAME"));
                        }
                    }
                    schema.put(t, cols);
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        schema.forEach((table, cols) -> sb.append("Table `").append(table).append("`: ")
                .append(String.join(", ", cols)).append("\n"));
        return sb.toString();
    }
}
