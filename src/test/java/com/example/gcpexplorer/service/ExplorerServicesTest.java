package com.example.gcpexplorer.service;

import com.example.gcpexplorer.client.GoogleApi;
import com.example.gcpexplorer.model.QueryRequest;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExplorerServicesTest {
    @Test void discoveryFiltersProjectsByUserPermissions() {
        var api = mock(GoogleApi.class);
        var auth = mock(Authentication.class);
        when(api.call(eq(auth), eq(HttpMethod.GET), contains("cloudresourcemanager"), isNull())).thenReturn(Map.of("projects", List.of(Map.of("projectId", "visible"), Map.of("projectId", "hidden"))));
        when(api.call(eq(auth), eq(HttpMethod.POST), contains("visible:testIamPermissions"), any())).thenReturn(Map.of("permissions", List.of("dataflow.jobs.list")));
        when(api.call(eq(auth), eq(HttpMethod.POST), contains("hidden:testIamPermissions"), any())).thenReturn(Map.of());
        var service = new ProjectService(api);
        ReflectionTestUtils.setField(service, "maxPages", 10);
        var projects = (List<?>) service.findAccessibleProjects(auth).get("projects");
        assertEquals(1, projects.size());
        assertEquals("visible", ((Map<?, ?>) projects.getFirst()).get("id"));
    }

    @Test void refusesInvalidPathIdentifiers() {
        var service = new DataflowService(mock(GoogleApi.class));
        assertThrows(IllegalArgumentException.class, () -> service.listJobs(mock(Authentication.class), "bad/project", ""));
    }

    @Test void spannerDeletesSessionEvenOnQueryFailure() {
        var api = mock(GoogleApi.class);
        var auth = mock(Authentication.class);
        var service = new SpannerService(api);
        when(api.call(eq(auth), eq(HttpMethod.POST), endsWith("/sessions"), any())).thenReturn(Map.of("name", "projects/p/instances/i/databases/d/sessions/s"));
        when(api.call(eq(auth), eq(HttpMethod.POST), endsWith(":executeSql"), any())).thenThrow(new IllegalStateException("failed"));
        assertThrows(IllegalStateException.class, () -> service.query(auth, "p", new QueryRequest("SELECT 1", "", "i", "d")));
        verify(api).call(eq(auth), eq(HttpMethod.DELETE), endsWith("/sessions/s"), isNull());
    }
    @Test void bigQueryUsesConfiguredLimitsAndLocation() {
        var api = mock(GoogleApi.class);
        var auth = mock(Authentication.class);
        var service = new BigQueryService(api);
        ReflectionTestUtils.setField(service, "maxRows", 1000);
        ReflectionTestUtils.setField(service, "maxBytes", "1000000000");
        when(api.call(eq(auth), eq(HttpMethod.POST), endsWith("/projects/p/queries"), any())).thenReturn(Map.of("jobComplete", true));
        service.query(auth, "p", new QueryRequest("SELECT 1", "US", null, null));
        verify(api).call(eq(auth), eq(HttpMethod.POST), endsWith("/projects/p/queries"), eq(Map.of(
            "query", "SELECT 1", "useLegacySql", false, "maxResults", 1000,
            "timeoutMs", 10000, "maximumBytesBilled", "1000000000", "location", "US")));
    }
    @Test void dataflowUpdatesOnlyRunningStreamingJobs() {
        var api = mock(GoogleApi.class);
        var auth = mock(Authentication.class);
        var service = new DataflowService(api);
        when(api.call(eq(auth), eq(HttpMethod.GET), contains("JOB_VIEW_SUMMARY"), isNull()))
            .thenReturn(Map.of("currentState", "JOB_STATE_FAILED", "type", "JOB_TYPE_STREAMING"))
            .thenReturn(Map.of("currentState", "JOB_STATE_RUNNING", "type", "JOB_TYPE_STREAMING"));
        assertThrows(IllegalArgumentException.class, () -> service.updateMaxWorkers(auth, "p", "us-central1", "job", 4));
        verify(api, never()).call(eq(auth), eq(HttpMethod.PUT), anyString(), any());
        service.updateMaxWorkers(auth, "p", "us-central1", "job", 4);
        verify(api).call(eq(auth), eq(HttpMethod.PUT), contains("updateMask=runtime_updatable_params.max_num_workers"), eq(Map.of("runtimeUpdatableParams", Map.of("maxNumWorkers", 4))));
    }

    @Test void bigQueryTableListingEncodesPageToken() {
        var api = mock(GoogleApi.class);
        var auth = mock(Authentication.class);
        new BigQueryService(api).listTables(auth, "p", "dataset", "next/+token");
        verify(api).call(eq(auth), eq(HttpMethod.GET), contains("/datasets/dataset/tables?maxResults=100&pageToken=next%2F%2Btoken"), isNull());
    }
}
