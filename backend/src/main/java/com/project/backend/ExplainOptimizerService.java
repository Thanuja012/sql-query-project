package com.project.backend;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.sql.*;
import java.util.*;
import java.util.regex.*;

@Service
public class ExplainOptimizerService {
    private final ObjectMapper mapper = new ObjectMapper();

    // 1. Reactive Query-Level Optimizer (EXPLAIN FORMAT=JSON + Alias Resolution)
    public Map<String, Object> analyzeAndRecommend(Connection conn, String selectSql) throws Exception {
        String explainJson = "";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("EXPLAIN FORMAT=JSON " + selectSql)) {
            if (rs.next()) {
                explainJson = rs.getString(1);
            }
        }

        // Map any SQL aliases (e.g., "FROM products p" -> "p" maps to "products")
        Map<String, String> aliasMap = extractTableAliases(selectSql);

        JsonNode root = mapper.readTree(explainJson);
        List<String> recommendations = new ArrayList<>();
        List<String> bottlenecks = new ArrayList<>();

        inspectNode(root, aliasMap, bottlenecks, recommendations);

        if (recommendations.isEmpty()) {
            recommendations.add("Query execution plan looks optimal! Existing indexes are being utilized effectively.");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rawExplainPlan", root);
        result.put("bottlenecks", bottlenecks);
        result.put("indexRecommendations", recommendations);
        return result;
    }

    private Map<String, String> extractTableAliases(String sql) {
        Map<String, String> map = new HashMap<>();
        Pattern p = Pattern.compile("(?i)\\b(?:FROM|JOIN)\\s+`?([a-zA-Z0-9_]+)`?(?:\\s+AS)?\\s+`?([a-zA-Z0-9_]+)`?");
        Matcher m = p.matcher(sql);
        Set<String> keywords = Set.of("WHERE", "ON", "GROUP", "ORDER", "LIMIT", "JOIN", "INNER", "LEFT", "RIGHT");
        while (m.find()) {
            String realTable = m.group(1);
            String alias = m.group(2);
            if (!keywords.contains(alias.toUpperCase())) {
                map.put(alias.toLowerCase(), realTable);
            }
        }
        return map;
    }

    private void inspectNode(JsonNode node, Map<String, String> aliasMap,
                             List<String> bottlenecks, List<String> recommendations) {
        if (node.isObject()) {
            if (node.has("table")) {
                JsonNode tableNode = node.get("table");
                String rawTable = tableNode.path("table_name").asText("");
                String realTable = aliasMap.getOrDefault(rawTable.toLowerCase(), rawTable);
                String accessType = tableNode.path("access_type").asText("");
                long rowsExamined = tableNode.path("rows_examined_per_scan").asLong(0);
                String condition = tableNode.path("attached_condition").asText("");

                if ("ALL".equalsIgnoreCase(accessType) && !realTable.isEmpty()) {
                    bottlenecks.add("Full Table Scan (access_type: ALL) detected on table `" + realTable + "` scanning ~" + rowsExamined + " rows.");
                    String suggestedCol = extractColumnFromCondition(condition, rawTable);
                    if (suggestedCol != null) {
                        recommendations.add("CREATE INDEX idx_" + realTable + "_" + suggestedCol + " ON `" + realTable + "`(`" + suggestedCol + "`);");
                    } else {
                        recommendations.add("Consider adding an index on frequently filtered or joined columns of table `" + realTable + "`.");
                    }
                }
            }
            node.properties().forEach(entry -> inspectNode(entry.getValue(), aliasMap, bottlenecks, recommendations));
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                inspectNode(item, aliasMap, bottlenecks, recommendations);
            }
        }
    }

    private String extractColumnFromCondition(String condition, String tableOrAlias) {
        Pattern p = Pattern.compile("`" + Pattern.quote(tableOrAlias) + "`\\.`([a-zA-Z0-9_]+)`");
        Matcher m = p.matcher(condition);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    // 2. Proactive Full Database Schema Auditor (Metadata & Structural Flaws)
    public List<Map<String, String>> auditFullSchema(Connection conn) throws SQLException {
        List<Map<String, String>> issues = new ArrayList<>();
        String catalog = conn.getCatalog();
        DatabaseMetaData meta = conn.getMetaData();

        try (ResultSet tables = meta.getTables(catalog, null, "%", new String[]{"TABLE"})) {
            while (tables.next()) {
                String table = tables.getString("TABLE_NAME");

                // Collect all currently indexed columns on this table
                Set<String> indexedCols = new HashSet<>();
                try (ResultSet idx = meta.getIndexInfo(catalog, null, table, false, false)) {
                    while (idx.next()) {
                        String col = idx.getString("COLUMN_NAME");
                        if (col != null) {
                            indexedCols.add(col.toLowerCase());
                        }
                    }
                }

                // Inspect columns for missing FK indexes, oversized VARCHARs, and nullable constraints
                try (ResultSet cols = meta.getColumns(catalog, null, table, "%")) {
                    while (cols.next()) {
                        String colName = cols.getString("COLUMN_NAME");
                        String typeName = cols.getString("TYPE_NAME");
                        int size = cols.getInt("COLUMN_SIZE");
                        int nullable = cols.getInt("NULLABLE");

                        // Rule A: Foreign key naming convention (*_id) without an index
                        if (colName.toLowerCase().endsWith("_id") && !indexedCols.contains(colName.toLowerCase())) {
                            issues.add(Map.of(
                                "table", table,
                                "severity", "HIGH",
                                "issue", "Unindexed foreign-key column `" + colName + "` causes slow JOIN full-table scans.",
                                "fix", "CREATE INDEX idx_" + table + "_" + colName + " ON `" + table + "`(`" + colName + "`);"
                            ));
                        }

                        // Rule B: Oversized VARCHAR columns
                        if ("VARCHAR".equalsIgnoreCase(typeName) && size >= 255) {
                            issues.add(Map.of(
                                "table", table,
                                "severity", "MEDIUM",
                                "issue", "Oversized VARCHAR(" + size + ") on `" + colName + "` wastes memory buffer allocation.",
                                "fix", "ALTER TABLE `" + table + "` MODIFY `" + colName + "` VARCHAR(100);"
                            ));
                        }

                        // Rule C: Nullable columns on key/amount fields
                        if (nullable == DatabaseMetaData.columnNullable &&
                           (colName.toLowerCase().endsWith("_id") || colName.toLowerCase().contains("amount"))) {
                            issues.add(Map.of(
                                "table", table,
                                "severity", "LOW",
                                "issue", "Column `" + colName + "` allows NULLs, reducing query optimizer selectivity.",
                                "fix", "ALTER TABLE `" + table + "` MODIFY `" + colName + "` " + typeName + " NOT NULL;"
                            ));
                        }
                    }
                }
            }
        }
        return issues;
    }
}
