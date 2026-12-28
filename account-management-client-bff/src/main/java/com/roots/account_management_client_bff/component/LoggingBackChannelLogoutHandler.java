package com.roots.account_management_client_bff.component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Slf4j
@RequiredArgsConstructor
public class LoggingBackChannelLogoutHandler implements LogoutHandler {
    private static final RequestMatcher BACK_CHANNEL_REQUEST = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/logout/connect/back-channel/{registrationId}");

    private final LogoutHandler delegate;

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        String registrationId = BACK_CHANNEL_REQUEST.matcher(request).getVariables().get("registrationId");
        log.info("performing back channel logout for registrationId={}", registrationId);
        delegate.logout(request, response, authentication);
    }
}
