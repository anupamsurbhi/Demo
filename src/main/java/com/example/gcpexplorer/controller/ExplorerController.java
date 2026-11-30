package com.example.gcpexplorer.controller;
import com.example.gcpexplorer.service.ProjectService;

import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints shared by all three modules. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ExplorerController {
    private final ProjectService projects;

    @GetMapping("/session")
    public Map<String, Object> session(Authentication authentication, CsrfToken csrf) {
        OidcUser user = (OidcUser) authentication.getPrincipal();
        return Map.of("name", Objects.toString(user.getFullName(), ""), "email", Objects.toString(user.getEmail(), ""), "csrfToken", csrf.getToken(), "csrfHeader", csrf.getHeaderName());
    }

    @GetMapping("/projects")
    public Map<String, Object> projects(Authentication authentication) {
        return projects.findAccessibleProjects(authentication);
    }
}
