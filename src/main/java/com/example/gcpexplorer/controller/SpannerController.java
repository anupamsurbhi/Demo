package com.example.gcpexplorer.controller;
import com.example.gcpexplorer.service.SpannerService;
import com.example.gcpexplorer.model.QueryRequest;

import java.util.Map;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{project}/spanner")
@RequiredArgsConstructor
public class SpannerController {
    private final SpannerService spanner;

    @GetMapping("/instances")
    public Map<String, Object> instances(Authentication user, @PathVariable String project) {
        return spanner.listInstances(user, project);
    }

    @GetMapping("/instances/{instance}/databases")
    public Map<String, Object> databases(Authentication user, @PathVariable String project, @PathVariable String instance) {
        return spanner.listDatabases(user, project, instance);
    }

    @GetMapping("/instances/{instance}/databases/{database}/tables")
    public Map<String, Object> tables(Authentication user, @PathVariable String project, @PathVariable String instance, @PathVariable String database) {
        return spanner.listTables(user, project, instance, database);
    }

    @PostMapping("/query")
    public Map<String, Object> query(Authentication user, @PathVariable String project, @Valid @RequestBody QueryRequest request) {
        return spanner.query(user, project, request);
    }
}
