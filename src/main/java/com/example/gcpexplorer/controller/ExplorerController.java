package com.example.gcpexplorer.controller;
import com.example.gcpexplorer.service.ProjectService;

import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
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
    private final Environment environment;

    @GetMapping("/session")
    public Map<String, Object> session(Authentication authentication, CsrfToken csrf) {
        if (environment.acceptsProfiles(Profiles.of("local"))) {
            return Map.of("name", "Local developer", "email", "Local application credentials", "mode", "local", "csrfToken", csrf.getToken(), "csrfHeader", csrf.getHeaderName());
        }
        OidcUser user = (OidcUser) authentication.getPrincipal();
        return Map.of("name", Objects.toString(user.getFullName(), ""), "email", Objects.toString(user.getEmail(), ""), "mode", "oauth", "csrfToken", csrf.getToken(), "csrfHeader", csrf.getHeaderName());
    }

    @GetMapping("/projects")
    public Map<String, Object> projects(Authentication authentication) {
        return projects.findAccessibleProjects(authentication);
    }
}
