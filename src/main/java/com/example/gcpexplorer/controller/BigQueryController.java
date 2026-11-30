package com.example.gcpexplorer.controller;
import com.example.gcpexplorer.service.BigQueryService;
import com.example.gcpexplorer.model.QueryRequest;

import java.util.Map;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{project}/bigquery")
@RequiredArgsConstructor
public class BigQueryController {
    private final BigQueryService bigQuery;

    @PostMapping("/query")
    public Map<String, Object> query(Authentication user, @PathVariable String project, @Valid @RequestBody QueryRequest request) {
        return bigQuery.query(user, project, request);
    }

    @GetMapping("/jobs/{job}/results")
    public Map<String, Object> results(Authentication user, @PathVariable String project, @PathVariable String job, @RequestParam String location, @RequestParam(defaultValue = "") String pageToken) {
        return bigQuery.getResults(user, project, job, location, pageToken);
    }
}
