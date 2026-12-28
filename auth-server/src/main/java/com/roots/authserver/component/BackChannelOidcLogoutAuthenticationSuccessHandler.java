package com.roots.authserver.component;

import java.io.IOException;
import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.oidc.authentication.OidcLogoutAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.oidc.web.authentication.OidcLogoutAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import com.roots.authserver.repository.CustomJdbcRegisteredClientRepository;
import com.roots.authserver.service.LogoutTokenService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;

/**
 * An {@link AuthenticationSuccessHandler} that sends back-channel logout notifications
 * to registered clients before clearing the remember-me cookie and delegating to
 * {@link OidcLogoutAuthenticationSuccessHandler} for the RP-Initiated Logout redirect.
 */
@Slf4j
@Component
public final class BackChannelOidcLogoutAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final String DEFAULT_REMEMBER_ME_COOKIE_NAME = "remember-me";

    private final OidcLogoutAuthenticationSuccessHandler delegate;
    private final CustomJdbcRegisteredClientRepository registeredClientRepository;
    private final LogoutTokenService logoutTokenService;

    private String rememberMeCookieName = DEFAULT_REMEMBER_ME_COOKIE_NAME;

    public BackChannelOidcLogoutAuthenticationSuccessHandler(
            CustomJdbcRegisteredClientRepository registeredClientRepository,
            LogoutTokenService logoutTokenService) {
        Assert.notNull(registeredClientRepository, "registeredClientRepository cannot be null");
        Assert.notNull(logoutTokenService, "logoutTokenService cannot be null");
        this.delegate = new OidcLogoutAuthenticationSuccessHandler();
        this.registeredClientRepository = registeredClientRepository;
        this.logoutTokenService = logoutTokenService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {

        if (authentication instanceof OidcLogoutAuthenticationToken logout) {
            OidcIdToken idToken = logout.getIdToken();
            String userGUID = idToken != null  ? idToken.getClaimAsString("userGUID") : null;
            log.info("OIDC logout initiated by userGUID={}, through clientId={}", userGUID, logout.getClientId());
        }

        HttpSession session = request.getSession(false);

        if (session != null) {
            List<RegisteredClient> registeredClients = registeredClientRepository.findAll();
            // Send back-channel logout notifications asynchronously so slow RPs don't block the redirect
            logoutTokenService.sendBackChannelLogoutAsync(registeredClients,
                    AuthorizationServerContextHolder.getContext().getIssuer(), authentication,
                    session);
        } else {
            log.warn("Session not found during logout; skipping back-channel logout notifications");
        }

        clearRememberMeCookie(request, response);
        this.delegate.onAuthenticationSuccess(request, response, authentication);
    }

    private void clearRememberMeCookie(HttpServletRequest request, HttpServletResponse response) {
        Cookie cookie = new Cookie(this.rememberMeCookieName, "");
        cookie.setMaxAge(0);
        cookie.setPath(getCookiePath(request));
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        response.addCookie(cookie);
    }

    private String getCookiePath(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        return contextPath.length() > 0 ? contextPath : "/";
    }

}
