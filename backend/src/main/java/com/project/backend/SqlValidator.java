package com.project.backend;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import org.springframework.stereotype.Component;

@Component
public class SqlValidator {

    public String cleanAndValidate(String rawAiOutput) {
        String sql = rawAiOutput.replaceAll("(?i)```sql", "")
                                .replaceAll("```", "")
                                .trim();
        if (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1).trim();
        }

        try {
            Statement statement = CCJSqlParserUtil.parse(sql);
            if (!(statement instanceof Select)) {
                throw new SecurityException("Blocked unsafe query: Only SELECT statements are allowed.");
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid SQL syntax generated: " + e.getMessage());
        }

        if (!sql.toUpperCase().contains("LIMIT")) {
            sql += " LIMIT 500";
        }
        return sql;
    }
}
