package com.example.gcpexplorer.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request shared by the query endpoints; each service uses its relevant fields. */
public record QueryRequest(@NotBlank @Size(max = 100000) String sql, String location, String instance, String database) {}
