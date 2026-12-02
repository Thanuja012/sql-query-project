package com.project.backend;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.sql.*;
import java.util.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "http://localhost:5173")
public class QueryController {

    private final DatabaseManager dbManager;
    private final AiSqlService aiSqlService;
    private final SqlValidator sqlValidator;
    private final ExplainOptimizerService optimizerService;

    public QueryController(DatabaseManager dbManager, AiSqlService aiSqlService,
                           SqlValidator sqlValidator, ExplainOptimizerService optimizerService) {
        this.dbManager = dbManager;
        this.aiSqlService = aiSqlService;
        this.sqlValidator = sqlValidator;
        this.optimizerService = optimizerService;
    }

    @PostMapping("/connect")
    public ResponseEntity<?> connect(@RequestBody Map<String, String> req) {
        try {
            Map<String, List<String>> schema = dbManager.connectAndGetSchema(
                    req.getOrDefault("host", "localhost"),
                    req.getOrDefault("port", "3306"),
                    req.get("dbName"),
                    req.get("username"),
                    req.get("password")
            );
            return ResponseEntity.ok(Map.of("status", "connected", "schema", schema));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/query")
    public ResponseEntity<?> askAndRun(@RequestBody Map<String, String> req) {
        try {
            String question = req.get("question");
            String customSql = req.get("sql");

            String schemaText = dbManager.getSchemaAsPromptString();
            String rawSql = (customSql != null && !customSql.isBlank())
                    ? customSql
                    : aiSqlService.generateSql(question, schemaText);

            String safeSql = sqlValidator.cleanAndValidate(rawSql);

            List<Map<String, Object>> rows = new ArrayList<>();
            Map<String, Object> optimizationReport;

            try (Connection conn = dbManager.getConnection()) {
                conn.setReadOnly(true);
                try (Statement stmt = conn.createStatement()) {
                    stmt.setQueryTimeout(10);
                    try (ResultSet rs = stmt.executeQuery(safeSql)) {
                        ResultSetMetaData meta = rs.getMetaData();
                        int colCount = meta.getColumnCount();
                        while (rs.next()) {
                            Map<String, Object> row = new LinkedHashMap<>();
                            for (int i = 1; i <= colCount; i++) {
                                row.put(meta.getColumnLabel(i), rs.getObject(i));
                            }
                            rows.add(row);
                        }
                    }
                }
                optimizationReport = optimizerService.analyzeAndRecommend(conn, safeSql);
            }

            return ResponseEntity.ok(Map.of(
                    "generatedSql", safeSql,
                    "rows", rows,
                    "optimization", optimizationReport
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
        @GetMapping("/schema/audit")
    public ResponseEntity<?> auditSchema() {
        try (Connection conn = dbManager.getConnection()) {
            return ResponseEntity.ok(Map.of("issues", optimizerService.auditFullSchema(conn)));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

}
