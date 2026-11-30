package com.example.gcpexplorer;

import com.example.gcpexplorer.client.GoogleApi;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LocalModeIntegrationTest {
    @Autowired MockMvc mvc;
    @MockitoBean GoogleApi google;

    @Test void localSessionAndProjectsWorkWithoutOAuthClient() throws Exception {
        when(google.call(any(Authentication.class), eq(HttpMethod.GET), contains("cloudresourcemanager"), isNull()))
            .thenReturn(Map.of("projects", List.of()));
        mvc.perform(get("/api/session")).andExpect(status().isOk())
            .andExpect(jsonPath("$.mode").value("local"))
            .andExpect(jsonPath("$.csrfToken").isNotEmpty());
        mvc.perform(get("/api/projects")).andExpect(status().isOk())
            .andExpect(jsonPath("$.projects").isArray());
        mvc.perform(post("/api/projects/p/bigquery/query")).andExpect(status().isForbidden());
    }
}
