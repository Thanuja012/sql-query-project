package com.project.backend;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class AiSqlService {
    private final ChatClient chatClient;

    public AiSqlService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

        public String generateSql(String userQuestion, String schemaContext) {
        String prompt = """
            You are an expert MySQL 8.0 database engineer.
            Given the following MySQL database schema:
            %s
            
            Convert the user's question into a single valid, read-only MySQL SELECT query.
            Rules:
            - Return ONLY raw SQL. Do NOT include explanations, comments, or markdown formatting.
            - Use exact table and column names from the schema above.
            - Do NOT use short table aliases like 'o' or 'c'; always write full table names (e.g., orders.status).
            - Never generate INSERT, UPDATE, DELETE, DROP, or ALTER statements.
            
            User Question: %s
            """.formatted(schemaContext, userQuestion);

        return chatClient.prompt()
                .user(prompt)
                .call()
                .content();
    }

}
