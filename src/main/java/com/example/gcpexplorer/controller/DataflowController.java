package com.example.gcpexplorer.controller;
import com.example.gcpexplorer.service.DataflowService;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{project}/dataflow")
@RequiredArgsConstructor
public class DataflowController {
    private final DataflowService dataflow;

    @GetMapping("/jobs")
    public Map<String, Object> jobs(Authentication user, @PathVariable String project, @RequestParam(defaultValue = "") String pageToken) {
        return dataflow.listJobs(user, project, pageToken);
    }

    public record MaxWorkersRequest(@NotNull @Min(1) Integer maxWorkers) {}

    @PutMapping("/jobs/{region}/{job}/max-workers")
    public Map<String, Object> maxWorkers(Authentication user, @PathVariable String project, @PathVariable String region, @PathVariable String job, @Valid @RequestBody MaxWorkersRequest request) {
        return dataflow.updateMaxWorkers(user, project, region, job, request.maxWorkers());
    }

    @GetMapping("/jobs/{region}/{job}")
    public Map<String, Object> job(Authentication user, @PathVariable String project, @PathVariable String region, @PathVariable String job) {
        return dataflow.getJobDiagnostics(user, project, region, job);
    }
}
