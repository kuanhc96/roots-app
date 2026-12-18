package com.roots.simple_resource_server;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/role")
public class RoleController {

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('PASTOR')")
    @GetMapping("/pastor")
    public String pastor() {
        log.info("Pastor endpoint reached");
        return "I am a pastor";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('DEACON')")
    @GetMapping("/deacon")
    public String deacon() {
        log.info("Deacon endpoint reached");
        return "I am a deacon";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('SMALL_GROUP_LEADER')")
    @GetMapping("/small-group-leader")
    public String smallGroupLeader() {
        log.info("Small Group Leader endpoint reached");
        return "I am a small group leader";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('VICE_SMALL_GROUP_LEADER')")
    @GetMapping("/vice-small-group-leader")
    public String viceSmallGroupLeader() {
        log.info("Vice Small Group Leader endpoint reached");
        return "I am a vice small group leader";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ') and hasRole('MEMBER')")
    @GetMapping("/member")
    public String member() {
        log.info("Member endpoint reached");
        return "I am a member";
    }

    @PreAuthorize("hasAuthority('WEB_CLIENT_READ')")
    @GetMapping("/guest")
    public String guest() {
        log.info("Guest endpoint reached");
        return "I am a guest";
    }
}
