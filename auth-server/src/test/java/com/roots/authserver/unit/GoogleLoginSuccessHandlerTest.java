package com.roots.authserver.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.WebAttributes;

import com.roots.authserver.component.GoogleLoginFailureHandler;
import com.roots.authserver.component.GoogleLoginSuccessHandler;
import com.roots.authserver.enums.SocialProvider;
import com.roots.authserver.exception.SocialLoginException;
import com.roots.authserver.model.SocialBinding;
import com.roots.authserver.model.UserCredential;
import com.roots.authserver.principal.SocialLoginAuthenticationToken;
import com.roots.authserver.repository.RoleRepository;
import com.roots.authserver.repository.SocialBindingRepository;
import com.roots.authserver.repository.UserCredentialRepository;
import com.roots.authserver.service.SocialLoginService;
import com.roots.authserver.service.UserCredentialService;

class GoogleLoginSuccessHandlerTest {
    private static final String LOCAL_EMAIL = "local@example.com";
    private final SocialLoginService socialLogin = mock(SocialLoginService.class);
    private final UserDetailsService users = mock(UserDetailsService.class);
    private final UserCredentialService userCredentialService = mock(UserCredentialService.class);
    private final GoogleLoginSuccessHandler handler =
            new GoogleLoginSuccessHandler(socialLogin, users, userCredentialService, "https://web.example.com", new GoogleLoginFailureHandler());
    private final OidcIdToken idToken = new OidcIdToken("id-token", Instant.now(),
            Instant.now().plusSeconds(60), Map.of("sub", "google-sub"));
    private final OidcUser googleUser = mock(OidcUser.class);
    private final Authentication googleAuthentication =
            UsernamePasswordAuthenticationToken.authenticated(googleUser, "", java.util.List.of());

    @BeforeEach
    void setUp() {
        when(googleUser.getIdToken()).thenReturn(idToken);
        when(userCredentialService.getUserCredentialByEmail(LOCAL_EMAIL))
                .thenReturn(new UserCredential(42L, "guid-42", LOCAL_EMAIL, "Local", "hash", true, true, false));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onAuthenticationSuccess_savedRequest_savesLocalAuthenticationAndRedirects() throws Exception {
        var original = new MockHttpServletRequest("GET", "/oauth2/authorize");
        original.setQueryString("client_id=client");
        var cache = new HttpSessionRequestCache();
        cache.saveRequest(original, new MockHttpServletResponse());
        var callback = callback(original);
        var response = new MockHttpServletResponse();
        var localUser = User.withUsername(LOCAL_EMAIL).password("unused")
                .authorities("member", "pastor").build();
        when(socialLogin.loginWithGoogle(idToken)).thenReturn(LOCAL_EMAIL);
        when(users.loadUserByUsername(LOCAL_EMAIL)).thenReturn(localUser);

        handler.onAuthenticationSuccess(callback, response, googleAuthentication);

        SecurityContext saved = (SecurityContext) callback.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(saved.getAuthentication()).isInstanceOf(SocialLoginAuthenticationToken.class);
        assertThat(saved.getAuthentication().isAuthenticated()).isTrue();
        assertThat(saved.getAuthentication().getPrincipal()).isSameAs(localUser);
        assertThat(saved.getAuthentication().getAuthorities())
                .extracting("authority").containsExactlyInAnyOrder("member", "pastor");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(saved.getAuthentication());
        assertThat(response.getRedirectedUrl()).startsWith("http://localhost/oauth2/authorize?client_id=client");
        assertThat(cache.getRequest(callback, response)).isNotNull();
        verify(socialLogin).loginWithGoogle(idToken);
        verify(users).loadUserByUsername(LOCAL_EMAIL);
    }

    @Test
    void onAuthenticationSuccess_noSavedRequest_redirectsToConfiguredWebClient() throws Exception {
        when(socialLogin.loginWithGoogle(idToken)).thenReturn(LOCAL_EMAIL);
        when(users.loadUserByUsername(LOCAL_EMAIL))
                .thenReturn(User.withUsername(LOCAL_EMAIL).password("unused").authorities("member").build());
        var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        var response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, googleAuthentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("https://web.example.com");
        assertThat(request.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                .isInstanceOf(SecurityContext.class);
    }

    @Test
    void onAuthenticationSuccess_boundAccountWithPendingFlags_authenticatesWithoutPendingStep() throws Exception {
        var credentials = mock(UserCredentialRepository.class);
        var bindings = mock(SocialBindingRepository.class);
        var actualService = new SocialLoginService(credentials, mock(RoleRepository.class), bindings,
                mock(PasswordEncoder.class));
        var actualHandler = new GoogleLoginSuccessHandler(actualService, users, userCredentialService, "https://web.example.com",
                new GoogleLoginFailureHandler());
        var verifiedToken = new OidcIdToken("verified-id-token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", "google-sub", "email", LOCAL_EMAIL, "email_verified", true));
        when(googleUser.getIdToken()).thenReturn(verifiedToken);
        when(bindings.findBySocialUserId("google-sub"))
                .thenReturn(Optional.of(new SocialBinding(1L, 42L, SocialProvider.GOOGLE, "google-sub")));
        when(credentials.findById(42L)).thenReturn(Optional.of(
                new UserCredential(42L, "guid", LOCAL_EMAIL, "Local", "hash", true, false, true)));
        when(users.loadUserByUsername(LOCAL_EMAIL))
                .thenReturn(User.withUsername(LOCAL_EMAIL).password("unused").authorities("member").build());
        var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        var response = new MockHttpServletResponse();

        actualHandler.onAuthenticationSuccess(request, response, googleAuthentication);

        var context = (SecurityContext) request.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(context.getAuthentication()).isInstanceOf(SocialLoginAuthenticationToken.class);
        assertThat(context.getAuthentication().isAuthenticated()).isTrue();
        assertThat(context.getAuthentication().getName()).isEqualTo(LOCAL_EMAIL);
        assertThat(response.getRedirectedUrl()).isEqualTo("https://web.example.com");
    }

    @Test
    void onAuthenticationSuccess_socialResolutionFails_clearsAuthenticationAndPreservesSavedRequest() throws Exception {
        when(socialLogin.loginWithGoogle(idToken)).thenThrow(new SocialLoginException("private-google-detail"));
        assertFailurePreservesSavedRequest();
    }

    @Test
    void onAuthenticationSuccess_localUserLookupFails_clearsAuthenticationAndPreservesSavedRequest() throws Exception {
        when(socialLogin.loginWithGoogle(idToken)).thenReturn(LOCAL_EMAIL);
        when(users.loadUserByUsername(LOCAL_EMAIL)).thenThrow(new UsernameNotFoundException("private-local-detail"));
        assertFailurePreservesSavedRequest();
    }

    @Test
    void onAuthenticationSuccess_failureWithoutSession_doesNotCreateSession() throws Exception {
        when(socialLogin.loginWithGoogle(idToken)).thenThrow(new SocialLoginException("private-detail"));
        var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        var response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, googleAuthentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("/sso/login?e=social_login_failed");
        assertThat(request.getSession(false)).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private void assertFailurePreservesSavedRequest() throws Exception {
        var original = new MockHttpServletRequest("GET", "/oauth2/authorize");
        var cache = new HttpSessionRequestCache();
        cache.saveRequest(original, new MockHttpServletResponse());
        var callback = callback(original);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(googleAuthentication);
        SecurityContextHolder.setContext(context);
        callback.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        var response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(callback, response, googleAuthentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("/sso/login?e=social_login_failed");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        var savedContext = (SecurityContext) callback.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(savedContext == null ? null : savedContext.getAuthentication()).isNull();
        assertThat(cache.getRequest(callback, response)).isNotNull();
        assertThat(callback.getSession(false).getAttribute(WebAttributes.AUTHENTICATION_EXCEPTION)).isNull();
    }

    private static MockHttpServletRequest callback(MockHttpServletRequest original) {
        var callback = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callback.setSession(original.getSession(false));
        return callback;
    }
}
