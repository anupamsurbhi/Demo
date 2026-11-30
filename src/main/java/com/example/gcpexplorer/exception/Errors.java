package com.example.gcpexplorer.exception;

import java.util.Map;
import java.io.UncheckedIOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientResponseException;

@RestControllerAdvice
public class Errors {
    @ExceptionHandler(RestClientResponseException.class) ResponseEntity<Map<String,String>> google(RestClientResponseException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", "Google API: " + e.getResponseBodyAsString()));
    }
    @ExceptionHandler(UncheckedIOException.class) ResponseEntity<Map<String,String>> credentials(UncheckedIOException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", e.getMessage()));
    }
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class}) ResponseEntity<Map<String,String>> invalid(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("error", "Invalid request: " + e.getMessage()));
    }
}
