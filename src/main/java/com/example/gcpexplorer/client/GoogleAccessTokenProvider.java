package com.example.gcpexplorer.client;

import org.springframework.security.core.Authentication;

/** Supplies the Google API token associated with the current application mode. */
public interface GoogleAccessTokenProvider {
    String accessToken(Authentication principal);
}
