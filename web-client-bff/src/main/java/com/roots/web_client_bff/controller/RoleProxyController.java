package com.roots.web_client_bff.controller;

import com.roots.web_client_bff.service.RoleProxyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/role")
@RequiredArgsConstructor
public class RoleProxyController {
    private final RoleProxyService roleProxyService;

    @GetMapping("/{role:pastor|deacon|small-group-leader|vice-small-group-leader|member|guest}")
    public ResponseEntity<String> getRole(@PathVariable String role, Authentication authentication,
                                          HttpServletRequest request, HttpServletResponse response) {
        log.info("Calling GET {}", role);
        return roleProxyService.forward(authentication, request, response, role);
    }
}
