package com.example.gcpexplorer.client;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
@RequiredArgsConstructor
public class GoogleApi {
    private final OAuth2AuthorizedClientRepository clients;
    private final OAuth2AuthorizedClientManager manager;
    private final HttpServletRequest request;
    private final HttpServletResponse response;
    private final RestClient http = RestClient.builder().build();

    @SuppressWarnings("unchecked")
    public Map<String,Object> call(Authentication principal, HttpMethod method, String uri, Object body) {
        OAuth2AuthorizeRequest authorize = OAuth2AuthorizeRequest.withClientRegistrationId("google").principal(principal)
            .attribute(HttpServletRequest.class.getName(), request).attribute(HttpServletResponse.class.getName(), response).build();
        OAuth2AuthorizedClient client = manager.authorize(authorize);
        if (client == null) throw new IllegalStateException("Google authorization expired; sign in again.");
        var spec = http.method(method).uri(uri).headers(h -> h.setBearerAuth(client.getAccessToken().getTokenValue()));
        if (body != null) spec.contentType(MediaType.APPLICATION_JSON).body(body);
        Map<String,Object> result = spec.retrieve().body(Map.class);
        return result == null ? Map.of() : result;
    }
}
