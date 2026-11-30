package com.example.gcpexplorer.service;
import com.example.gcpexplorer.client.GoogleApi;
import com.example.gcpexplorer.util.ResourceNames;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

@Service
@RequiredArgsConstructor
public class DataflowService {
    private static final String DATAFLOW = "https://dataflow.googleapis.com/v1b3/projects/";
    private final GoogleApi google;

    public Map<String, Object> listJobs(Authentication user, String project, String pageToken) {
        String url = DATAFLOW + ResourceNames.id(project) + "/jobs:aggregated?pageSize=100&view=JOB_VIEW_SUMMARY" + (pageToken.isEmpty() ? "" : "&pageToken=" + ResourceNames.encode(pageToken));
        return google.call(user, HttpMethod.GET, url, null);
    }

    public Map<String, Object> updateMaxWorkers(Authentication user, String project, String region, String job, int maxWorkers) {
        if (maxWorkers < 1) throw new IllegalArgumentException("Maximum workers must be at least 1");
        String url = DATAFLOW + ResourceNames.id(project) + "/locations/" + ResourceNames.id(region) + "/jobs/" + ResourceNames.id(job);
        var current = google.call(user, HttpMethod.GET, url + "?view=JOB_VIEW_SUMMARY", null);
        if (!"JOB_STATE_RUNNING".equals(current.get("currentState")) || !"JOB_TYPE_STREAMING".equals(current.get("type"))) {
            throw new IllegalArgumentException("Worker limits can only be updated on running streaming jobs");
        }
        return google.call(user, HttpMethod.PUT, url + "?updateMask=runtime_updatable_params.max_num_workers", Map.of("runtimeUpdatableParams", Map.of("maxNumWorkers", maxWorkers)));
    }

    public Map<String, Object> getJobDiagnostics(Authentication user, String project, String region, String job) {
        String url = DATAFLOW + ResourceNames.id(project) + "/locations/" + ResourceNames.id(region) + "/jobs/" + ResourceNames.id(job);
        Map<String, Object> result = new LinkedHashMap<>();
        for (var entry : Map.of("job", "?view=JOB_VIEW_ALL", "messages", "/messages?pageSize=100&minimumImportance=JOB_MESSAGE_WARNING", "metrics", "/metrics", "execution", "/executionDetails").entrySet()) {
            try {
                result.put(entry.getKey(), google.call(user, HttpMethod.GET, url + entry.getValue(), null));
            } catch (RestClientResponseException e) {
                result.put(entry.getKey(), Map.of("error", "Google API returned " + e.getStatusCode()));
            }
        }
        try {
            result.put("logs", google.call(user, HttpMethod.POST, "https://logging.googleapis.com/v2/entries:list", Map.of(
                "resourceNames", List.of("projects/" + ResourceNames.id(project)),
                "filter", "resource.type=\"dataflow_step\" AND resource.labels.job_id=\"" + ResourceNames.id(job) + "\" AND severity>=ERROR",
                "orderBy", "timestamp desc", "pageSize", 100)));
        } catch (RestClientResponseException e) {
            result.put("logs", Map.of("error", "Google API returned " + e.getStatusCode()));
        }
        return result;
    }
}
