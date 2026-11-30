package com.example.gcpexplorer.client;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
@RequiredArgsConstructor
public class GoogleApi {
    private final GoogleAccessTokenProvider tokens;
    private final RestClient http = RestClient.builder().build();

    @SuppressWarnings("unchecked")
    public Map<String,Object> call(Authentication principal, HttpMethod method, String uri, Object body) {
        String token = tokens.accessToken(principal);
        var spec = http.method(method).uri(uri).headers(h -> h.setBearerAuth(token));
        if (body != null) spec.contentType(MediaType.APPLICATION_JSON).body(body);
        Map<String,Object> result = spec.retrieve().body(Map.class);
        return result == null ? Map.of() : result;
    }
}
