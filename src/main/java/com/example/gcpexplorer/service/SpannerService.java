package com.example.gcpexplorer.service;
import com.example.gcpexplorer.client.GoogleApi;
import com.example.gcpexplorer.model.QueryRequest;
import com.example.gcpexplorer.util.ResourceNames;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SpannerService {
    private static final String SPANNER = "https://spanner.googleapis.com/v1/projects/";
    private final GoogleApi google;
    @Value("${explorer.max-query-rows:1000}") private int maxRows;

    public Map<String, Object> listInstances(Authentication user, String project) {
        return google.call(user, HttpMethod.GET, SPANNER + ResourceNames.id(project) + "/instances?pageSize=100", null);
    }

    public Map<String, Object> listDatabases(Authentication user, String project, String instance) {
        return google.call(user, HttpMethod.GET, SPANNER + ResourceNames.id(project) + "/instances/" + ResourceNames.id(instance) + "/databases?pageSize=100", null);
    }

    public Map<String, Object> listTables(Authentication user, String project, String instance, String database) {
        String url = SPANNER + ResourceNames.id(project) + "/instances/" + ResourceNames.id(instance) + "/databases/" + ResourceNames.id(database);
        var metadata = google.call(user, HttpMethod.GET, url, null);
        String dialect = Objects.toString(metadata.get("databaseDialect"), "GOOGLE_STANDARD_SQL");
        String sql = "SELECT table_schema, table_name, table_type FROM information_schema.tables WHERE LOWER(table_schema) NOT IN ('information_schema', 'spanner_sys', 'pg_catalog', 'pg_toast') AND table_type IN ('BASE TABLE', 'VIEW') ORDER BY table_schema, table_name";
        var result = query(user, project, new QueryRequest(sql, null, instance, database));
        return Map.of("dialect", dialect, "rows", result.getOrDefault("rows", List.of()), "truncated", result.getOrDefault("truncated", false));
    }

    public Map<String, Object> query(Authentication user, String project, QueryRequest request) {
        String base = SPANNER + ResourceNames.id(project) + "/instances/" + ResourceNames.id(request.instance()) + "/databases/" + ResourceNames.id(request.database());
        var session = google.call(user, HttpMethod.POST, base + "/sessions", Map.of());
        String name = Objects.toString(session.get("name"), "");
        if (!name.startsWith("projects/" + project + "/instances/" + request.instance() + "/databases/" + request.database() + "/sessions/")) {
            throw new IllegalStateException("Invalid session returned by Google");
        }
        String sessionUrl = "https://spanner.googleapis.com/v1/" + name;
        try {
            var result = new LinkedHashMap<>(google.call(user, HttpMethod.POST, sessionUrl + ":executeSql", Map.of("sql", request.sql(), "transaction", Map.of("singleUse", Map.of("readOnly", Map.of("strong", true))))));
            var rows = (List<?>) result.getOrDefault("rows", List.of());
            result.put("truncated", rows.size() > maxRows);
            result.put("rows", rows.subList(0, Math.min(rows.size(), maxRows)));
            return result;
        } finally {
            try { google.call(user, HttpMethod.DELETE, sessionUrl, null); }
            catch (Exception ignored) { /* The server-side session expires if cleanup fails. */ }
        }
    }
}
