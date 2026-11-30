package com.example.gcpexplorer.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Validates resource path segments and encodes query parameters for Google API URLs. */
public final class ResourceNames {
    private ResourceNames() {}

    public static String id(String value) {
        if (value == null || !value.matches("[a-zA-Z0-9][a-zA-Z0-9._:-]{0,254}")) {
            throw new IllegalArgumentException("Invalid resource identifier");
        }
        return value;
    }

    public static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
