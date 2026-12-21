package com.roots.simple_resource_server;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/role")
public class RoleController {
    private static final String CLIENT_REGISTRATION_ID_HEADER = "X-Client-Registration-Id";

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('PASTOR')")
    @GetMapping("/pastor")
    public String pastor(@RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Pastor endpoint reached by client registration={}", sanitize(registrationId));
        return "I am a pastor";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('DEACON')")
    @GetMapping("/deacon")
    public String deacon(@RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Deacon endpoint reached by client registration={}", sanitize(registrationId));
        return "I am a deacon";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('SMALL_GROUP_LEADER')")
    @GetMapping("/small-group-leader")
    public String smallGroupLeader(
            @RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Small Group Leader endpoint reached by client registration={}", sanitize(registrationId));
        return "I am a small group leader";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('VICE_SMALL_GROUP_LEADER')")
    @GetMapping("/vice-small-group-leader")
    public String viceSmallGroupLeader(
            @RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Vice Small Group Leader endpoint reached by client registration={}", sanitize(registrationId));
        return "I am a vice small group leader";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('MEMBER')")
    @GetMapping("/member")
    public String member(@RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Member endpoint reached by client registration={}", sanitize(registrationId));
        return "I am a member";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ')")
    @GetMapping("/guest")
    public String guest(@RequestHeader(value = CLIENT_REGISTRATION_ID_HEADER, required = false) String registrationId) {
        log.info("Guest endpoint reached by client registration {}", sanitize(registrationId));
        return "I am a guest";
    }

    private static String sanitize(String registrationId) {
        return registrationId == null ? null : registrationId.replaceAll("[\\p{Cntrl}\\u2028\\u2029]", "?");
    }
}
