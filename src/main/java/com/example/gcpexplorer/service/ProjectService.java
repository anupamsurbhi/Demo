package com.example.gcpexplorer.service;
import com.example.gcpexplorer.client.GoogleApi;
import com.example.gcpexplorer.util.ResourceNames;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

@Service
@RequiredArgsConstructor
public class ProjectService {
    private static final String CRM = "https://cloudresourcemanager.googleapis.com/v1/projects";
    private final GoogleApi google;
    @Value("${explorer.max-project-pages:10}") private int maxPages;

    @SuppressWarnings("unchecked")
    public Map<String, Object> findAccessibleProjects(Authentication user) {
        List<Map<String, Object>> found = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        String token = "";
        for (int page = 0; page < maxPages; page++) {
            var response = google.call(user, HttpMethod.GET, CRM + "?pageSize=100&filter=" + ResourceNames.encode("lifecycleState:ACTIVE") + (token.isEmpty() ? "" : "&pageToken=" + ResourceNames.encode(token)), null);
            var projects = (List<Map<String, Object>>) response.getOrDefault("projects", List.of());
            for (var project : projects) {
                String projectId = Objects.toString(project.get("projectId"), "");
                if (projectId.isEmpty()) continue;
                try {
                    var permissions = google.call(user, HttpMethod.POST, CRM + "/" + ResourceNames.id(projectId) + ":testIamPermissions", Map.of("permissions", List.of("dataflow.jobs.list", "spanner.instances.list", "bigquery.jobs.create", "bigquery.datasets.get")));
                    List<?> allowed = (List<?>) permissions.getOrDefault("permissions", List.of());
                    List<String> modules = new ArrayList<>();
                    if (allowed.contains("dataflow.jobs.list")) modules.add("dataflow");
                    if (allowed.contains("spanner.instances.list")) modules.add("spanner");
                    if (allowed.contains("bigquery.jobs.create") || allowed.contains("bigquery.datasets.get")) modules.add("bigquery");
                    if (!modules.isEmpty()) found.add(Map.of("id", projectId, "name", Objects.toString(project.get("name"), projectId), "modules", modules));
                } catch (RestClientResponseException e) {
                    warnings.add("Could not check permissions for " + projectId);
                }
            }
            token = Objects.toString(response.get("nextPageToken"), "");
            if (token.isEmpty()) break;
        }
        return Map.of("projects", found, "truncated", !token.isEmpty(), "warnings", warnings);
    }
}
