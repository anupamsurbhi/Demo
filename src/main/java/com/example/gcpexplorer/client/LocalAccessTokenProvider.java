package com.example.gcpexplorer.client;

import com.google.auth.oauth2.GoogleCredentials;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class LocalAccessTokenProvider implements GoogleAccessTokenProvider {
    private volatile GoogleCredentials credentials;

    @Override public String accessToken(Authentication principal) {
        try {
            GoogleCredentials current = credentials();
            current.refreshIfExpired();
            return current.getAccessToken().getTokenValue();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load or refresh local Application Default Credentials. Run gcloud auth application-default login.", e);
        }
    }

    private synchronized GoogleCredentials credentials() throws IOException {
        if (credentials == null) credentials = GoogleCredentials.getApplicationDefault()
            .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
        return credentials;
    }
}
