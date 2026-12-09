package com.roots.authserver.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.RememberMeAuthenticationProvider;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.oidc.authentication.OidcAuthorizationCodeAuthenticationProvider;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import com.roots.authserver.component.GuestAuthenticationProvider;
import com.roots.authserver.component.MfaAwareDaoAuthenticationProvider;
import com.roots.authserver.config.SecurityConfig;

class GoogleAuthenticationManagerTest {
    @Test
    void authenticationManager_oidcLoginProvider_supportsOAuth2LoginAuthenticationToken() {
        var password = mock(MfaAwareDaoAuthenticationProvider.class);
        var rememberMe = mock(RememberMeAuthenticationProvider.class);
        var guest = mock(GuestAuthenticationProvider.class);
        var config = new SecurityConfig();
        var google = config.googleAuthenticationProvider();
        var manager = (ProviderManager) config.authenticationManager(
                password, rememberMe, guest, mock(JwtDecoder.class), google);

        assertThat(manager.getProviders()).contains(password, rememberMe, guest, google);
        assertThat(manager.getProviders()).anyMatch(provider ->
                provider instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider);
        assertThat(manager.getProviders()).filteredOn(OidcAuthorizationCodeAuthenticationProvider.class::isInstance)
                .singleElement().satisfies(provider ->
                        assertThat(provider.supports(OAuth2LoginAuthenticationToken.class)).isTrue());
    }
}
