package com.example.gcpexplorer.service;
import com.example.gcpexplorer.client.GoogleApi;
import com.example.gcpexplorer.model.QueryRequest;
import com.example.gcpexplorer.util.ResourceNames;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BigQueryService {
    private static final String BIGQUERY = "https://bigquery.googleapis.com/bigquery/v2/projects/";
    private final GoogleApi google;
    @Value("${explorer.max-query-rows:1000}") private int maxRows;
    @Value("${explorer.bigquery-maximum-bytes-billed:1000000000}") private String maxBytes;

    public Map<String, Object> listDatasets(Authentication user, String project, String pageToken) {
        String url = BIGQUERY + ResourceNames.id(project) + "/datasets?maxResults=100" + (pageToken.isEmpty() ? "" : "&pageToken=" + ResourceNames.encode(pageToken));
        return google.call(user, HttpMethod.GET, url, null);
    }

    public Map<String, Object> listTables(Authentication user, String project, String dataset, String pageToken) {
        String url = BIGQUERY + ResourceNames.id(project) + "/datasets/" + ResourceNames.id(dataset) + "/tables?maxResults=100" + (pageToken.isEmpty() ? "" : "&pageToken=" + ResourceNames.encode(pageToken));
        return google.call(user, HttpMethod.GET, url, null);
    }

    public Map<String, Object> dataset(Authentication user, String project, String dataset) {
        return google.call(user, HttpMethod.GET, BIGQUERY + ResourceNames.id(project) + "/datasets/" + ResourceNames.id(dataset), null);
    }

    public Map<String, Object> query(Authentication user, String project, QueryRequest request) {
        Map<String, Object> body = new HashMap<>(Map.of("query", request.sql(), "useLegacySql", false, "maxResults", maxRows, "timeoutMs", 10000, "maximumBytesBilled", maxBytes));
        if (request.location() != null && !request.location().isBlank()) body.put("location", ResourceNames.id(request.location()));
        return google.call(user, HttpMethod.POST, BIGQUERY + ResourceNames.id(project) + "/queries", body);
    }

    public Map<String, Object> getResults(Authentication user, String project, String job, String location, String pageToken) {
        String url = BIGQUERY + ResourceNames.id(project) + "/queries/" + ResourceNames.id(job) + "?maxResults=" + maxRows + "&timeoutMs=10000&location=" + ResourceNames.encode(ResourceNames.id(location)) + (pageToken.isEmpty() ? "" : "&pageToken=" + ResourceNames.encode(pageToken));
        return google.call(user, HttpMethod.GET, url, null);
    }
}
