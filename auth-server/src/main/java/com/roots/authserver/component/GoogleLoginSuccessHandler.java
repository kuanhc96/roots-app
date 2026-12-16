package com.roots.authserver.component;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import com.roots.authserver.principal.SocialLoginAuthenticationToken;
import com.roots.authserver.exception.SocialLoginException;
import com.roots.authserver.repository.UserCredentialRepository;
import com.roots.authserver.service.SocialLoginService;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
    private final SocialLoginService socialLoginService;
    private final UserDetailsService userDetailsService;
    private final UserCredentialRepository userCredentialRepository;
    private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final SavedRequestAwareAuthenticationSuccessHandler success = new SavedRequestAwareAuthenticationSuccessHandler();
    private final GoogleLoginFailureHandler failure;

    public GoogleLoginSuccessHandler(SocialLoginService socialLoginService, UserDetailsService userDetailsService,
            UserCredentialRepository userCredentialRepository,
            @Value("${web-client.location:http://localhost:3000}") String webClientLocation,
            GoogleLoginFailureHandler failure) {
        this.socialLoginService = socialLoginService;
        this.userDetailsService = userDetailsService;
        this.userCredentialRepository = userCredentialRepository;
        this.failure = failure;
        success.setDefaultTargetUrl(webClientLocation);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        SocialLoginAuthenticationToken local;
        String userGUID;
        try {
            OidcUser googleUser = (OidcUser) authentication.getPrincipal();
            String email = socialLoginService.loginWithGoogle(googleUser.getIdToken());
            UserDetails user = userDetailsService.loadUserByUsername(email);
            userGUID = userCredentialRepository.findByEmail(email)
                    .map(credential -> credential.userGuid())
                    .orElse(null);
            local = new SocialLoginAuthenticationToken(user, user.getAuthorities());
        } catch (SocialLoginException | AuthenticationException | DataAccessException ex) {
            SecurityContextHolder.clearContext();
            contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
            failure.onAuthenticationFailure(request, response,
                    new AuthenticationServiceException("Social login failed", ex));
            return;
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(local);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        if (userGUID != null) {
            log.info("Social login succeeded: provider=google userGUID={}", userGUID);
        } else {
            log.warn("Social login succeeded but userGUID is unavailable: provider=google");
        }
        success.onAuthenticationSuccess(request, response, local);
    }
}
