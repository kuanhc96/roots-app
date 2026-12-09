package com.roots.authserver.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;

import com.roots.authserver.config.GoogleOAuth2Config;

class GoogleOAuth2ConfigTest {
    private final GoogleOAuth2Config config = new GoogleOAuth2Config();

    @Test
    void clientRegistration_externalLocationWithPrefixAndTrailingSlashes_usesFixedConfidentialRedirect() {
        var registrations = registrations();
        var google = registrations.findByRegistrationId("google");

        assertThat(google.getClientId()).isEqualTo("google-client");
        assertThat(google.getClientSecret()).isEqualTo("server-secret");
        assertThat(google.getClientAuthenticationMethod()).isEqualTo(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);
        assertThat(google.getRedirectUri()).isEqualTo("https://auth.example.com/auth-server/login/oauth2/code/google");
        assertThat(google.getScopes()).containsExactlyInAnyOrder("openid", "email", "profile");
    }

    @Test
    void resolve_googleRequest_storesPkceAndNonceForCallbackWithoutOfflineAccess() throws Exception {
        var resolver = config.googleAuthorizationRequestResolver(registrations());
        var request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setServletPath("/oauth2/authorization/google");
        request.setServerName("untrusted.example");

        OAuth2AuthorizationRequest authorization = resolver.resolve(request);

        assertThat(authorization).isNotNull();
        assertThat(authorization.getRedirectUri())
                .isEqualTo("https://auth.example.com/auth-server/login/oauth2/code/google");
        assertThat(authorization.getState()).isNotBlank();
        assertThat(authorization.getAdditionalParameters()).doesNotContainKey("access_type");
        assertThat(authorization.getScopes()).doesNotContain("offline_access");

        var repository = new HttpSessionOAuth2AuthorizationRequestRepository();
        repository.saveAuthorizationRequest(authorization, request, new MockHttpServletResponse());
        var callback = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callback.setSession(request.getSession(false));
        callback.setParameter("state", authorization.getState());
        OAuth2AuthorizationRequest saved = repository.loadAuthorizationRequest(callback);

        assertThat(saved).isNotNull();
        String verifier = saved.getAttribute(PkceParameterNames.CODE_VERIFIER);
        String nonce = saved.getAttribute("nonce");
        assertThat(verifier).isNotBlank();
        assertThat(nonce).isNotBlank();
        assertThat(authorization.getAdditionalParameters())
                .containsEntry(PkceParameterNames.CODE_CHALLENGE_METHOD, "S256")
                .containsEntry(PkceParameterNames.CODE_CHALLENGE, sha256(verifier))
                .containsEntry("nonce", sha256(nonce));
        assertThat(authorization.getAuthorizationRequestUri()).doesNotContain("access_type=offline");

        OAuth2AuthorizationRequest another = resolver.resolve(request);
        assertThat(another.getState()).isNotEqualTo(authorization.getState());
        assertThat((String) another.getAttribute(PkceParameterNames.CODE_VERIFIER)).isNotEqualTo(verifier);
        assertThat((String) another.getAttribute("nonce")).isNotEqualTo(nonce);
    }

    @Test
    void authorizedClientRepository_saveAndRemove_neverPersistsClientOrCreatesSession() {
        var repository = config.transientGoogleAuthorizedClientRepository();
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var principal = UsernamePasswordAuthenticationToken.authenticated("user", "", java.util.List.of());
        var client = mock(OAuth2AuthorizedClient.class);

        repository.saveAuthorizedClient(client, principal, request, response);
        assertThat((OAuth2AuthorizedClient) repository.loadAuthorizedClient("google", principal, request)).isNull();
        repository.removeAuthorizedClient("google", principal, request, response);

        assertThat((OAuth2AuthorizedClient) repository.loadAuthorizedClient("google", principal, request)).isNull();
        assertThat(request.getSession(false)).isNull();
        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
    }

    private ClientRegistrationRepository registrations() {
        return config.clientRegistrationRepository("google-client", "server-secret",
                "https://auth.example.com/auth-server///");
    }

    private static String sha256(String input) throws Exception {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.US_ASCII)));
    }
}
