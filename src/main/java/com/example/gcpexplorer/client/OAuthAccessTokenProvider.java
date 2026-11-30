package com.example.gcpexplorer.client;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.stereotype.Component;

@Component
@Profile("!local")
@RequiredArgsConstructor
public class OAuthAccessTokenProvider implements GoogleAccessTokenProvider {
    private final OAuth2AuthorizedClientManager manager;
    private final HttpServletRequest request;
    private final HttpServletResponse response;

    @Override public String accessToken(Authentication principal) {
        var authorization = OAuth2AuthorizeRequest.withClientRegistrationId("google").principal(principal)
            .attribute(HttpServletRequest.class.getName(), request).attribute(HttpServletResponse.class.getName(), response).build();
        var client = manager.authorize(authorization);
        if (client == null) throw new IllegalStateException("Google authorization expired; sign in again.");
        return client.getAccessToken().getTokenValue();
    }
}
