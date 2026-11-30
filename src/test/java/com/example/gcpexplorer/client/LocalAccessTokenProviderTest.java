package com.example.gcpexplorer.client;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class LocalAccessTokenProviderTest {
    @Test void refreshesAndReturnsTheApplicationDefaultCredentialsToken() throws Exception {
        var credentials = mock(GoogleCredentials.class);
        when(credentials.getAccessToken()).thenReturn(new AccessToken("local-token", new Date(System.currentTimeMillis() + 60000)));
        var provider = new LocalAccessTokenProvider();
        ReflectionTestUtils.setField(provider, "credentials", credentials);
        assertEquals("local-token", provider.accessToken(null));
        verify(credentials).refreshIfExpired();
    }
}
