package com.roots.authserver.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.roots.authserver.component.BackChannelOidcLogoutAuthenticationSuccessHandler;
import com.roots.authserver.component.GuestAuthenticationProvider;
import com.roots.authserver.component.GoogleLoginSuccessHandler;
import com.roots.authserver.component.GoogleLoginFailureHandler;
import com.roots.authserver.component.MfaAwareDaoAuthenticationProvider;
import com.roots.authserver.component.MfaAwareRememberMeAuthenticationProvider;
import com.roots.authserver.component.MfaRedirectAuthenticationSuccessHandler;
import com.roots.authserver.component.RememberMeOidcLogoutAuthenticationSuccessHandler;
import com.roots.authserver.component.SpaLoginEntryPoint;
import com.roots.authserver.enums.ErrorCode;
import com.roots.authserver.repository.UserCredentialRepository;
import com.roots.authserver.service.UserCredentialService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.RememberMeAuthenticationProvider;
import com.roots.authserver.service.InMemoryOneTimePinService;

import org.springframework.security.authentication.ott.JdbcOneTimeTokenService;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.oidc.authentication.OidcAuthorizationCodeAuthenticationProvider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.server.authorization.oidc.web.authentication.OidcLogoutAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices.RememberMeTokenAlgorithm;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${remember-me.key}")
    private String rememberMeKey;

    @Value("${remember-me.token-validity-seconds}")
    private int rememberMeTokenValiditySeconds;

    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerSecurityFilterChain(
            HttpSecurity http,
            BackChannelOidcLogoutAuthenticationSuccessHandler backChannelOidcLogoutAuthenticationSuccessHandler
    ) throws Exception {
        http
                .oauth2AuthorizationServer((authorizationServer) -> {
                    http.securityMatcher(authorizationServer.getEndpointsMatcher());
                    authorizationServer.oidc(oidc -> oidc.logoutEndpoint(logout -> logout.logoutResponseHandler(backChannelOidcLogoutAuthenticationSuccessHandler)));
                })
                .authorizeHttpRequests((authorize) -> authorize.anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new SpaLoginEntryPoint(),
                                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)
                        )
                );

        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain defaultSecurityFilterChain(
            HttpSecurity http,
            AuthenticationManager authenticationManager,
            MfaRedirectAuthenticationSuccessHandler successHandler,
            TokenBasedRememberMeServices rememberMeServices,
            RememberMeAuthenticationFilter rememberMeAuthenticationFilter,
            LoginCsrfTokenCookieFilter loginCsrfTokenCookieFilter,
            GoogleLoginSuccessHandler googleLoginSuccessHandler,
            GoogleLoginFailureHandler googleLoginFailureHandler,
            OAuth2AuthorizationRequestResolver googleAuthorizationRequestResolver,
            OAuth2AuthorizedClientRepository transientGoogleAuthorizedClientRepository) throws Exception {
        CsrfTokenRequestAttributeHandler csrfTokenRequestAttributeHandler = new CsrfTokenRequestAttributeHandler();
        http
                .authenticationManager(authenticationManager)
                .authorizeHttpRequests(auth -> auth
                        .anyRequest().permitAll()
                )
                .rememberMe(rm -> rm.rememberMeServices(rememberMeServices))
                .addFilterAfter(rememberMeAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .formLogin(form -> form
                        .loginPage("/sso/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .successHandler(successHandler)
                        // Every AuthenticationException (unknown email, wrong password)
                        // lands on the same code so responses never reveal whether an
                        // email has an account. The Nuxt login page maps the code to
                        // display text (frontend/utils/errorMessages.ts).
                        .failureUrl("/sso/login?e=" + ErrorCode.INVALID_LOGIN)
                )
                .oauth2Login(oauth -> oauth
                        .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(googleAuthorizationRequestResolver))
                        .authorizedClientRepository(transientGoogleAuthorizedClientRepository)
                        .successHandler(googleLoginSuccessHandler)
                        .failureHandler(googleLoginFailureHandler)
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                )
                .csrf(csrfConfig -> csrfConfig
                        .csrfTokenRequestHandler(csrfTokenRequestAttributeHandler)
                        .ignoringRequestMatchers("/**/test")
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                )
                .addFilterAfter(loginCsrfTokenCookieFilter, CsrfFilter.class);

        return http.build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopesConverter = new JwtGrantedAuthoritiesConverter();
        scopesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(scopesConverter);

        return converter;
    }

    @Bean
    public UserDetailsService userDetailsService(DataSource dataSource) {
        JdbcUserDetailsManager manager = new JdbcUserDetailsManager(dataSource);
        manager.setUsersByUsernameQuery(
                "SELECT email, password, true FROM user_credential WHERE email = ?"
        );
        manager.setAuthoritiesByUsernameQuery(
                "SELECT uc.email, r.role_name " +
                "FROM user_credential uc JOIN role r ON r.credential_id = uc.id " +
                "WHERE uc.email = ?"
        );
        return manager;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public UsernamePasswordAuthenticationFilter usernamePasswordAuthenticationFilter(AuthenticationManager authenticationManager, RememberMeServices rememberMeServices) {
        UsernamePasswordAuthenticationFilter usernamePasswordAuthenticationFilter = new UsernamePasswordAuthenticationFilter(authenticationManager);
        usernamePasswordAuthenticationFilter.setRememberMeServices(rememberMeServices);
        return usernamePasswordAuthenticationFilter;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            MfaAwareDaoAuthenticationProvider authenticationProvider,
            RememberMeAuthenticationProvider rememberMeAuthenticationProvider,
            GuestAuthenticationProvider guestAuthenticationProvider,
            JwtDecoder jwtDecoder,
            OidcAuthorizationCodeAuthenticationProvider googleAuthenticationProvider) {
        // Because this chain pins an explicit AuthenticationManager, the resource
        // server's BearerTokenAuthenticationFilter delegates here. Register a
        // JwtAuthenticationProvider so BearerTokenAuthenticationTokens can be
        // authenticated (e.g. the INTEGRATION_TEST_CLIENT client_credentials token).
        JwtAuthenticationProvider jwtAuthenticationProvider = new JwtAuthenticationProvider(jwtDecoder);
        jwtAuthenticationProvider.setJwtAuthenticationConverter(jwtAuthenticationConverter());
        return new ProviderManager(
                authenticationProvider,
                rememberMeAuthenticationProvider,
                guestAuthenticationProvider,
                jwtAuthenticationProvider,
                googleAuthenticationProvider);
    }

    @Bean
    public OidcAuthorizationCodeAuthenticationProvider googleAuthenticationProvider() {
        OidcUserService oidcUsers = new OidcUserService();
        oidcUsers.setRetrieveUserInfo(request -> false);
        return new OidcAuthorizationCodeAuthenticationProvider(
                new RestClientAuthorizationCodeTokenResponseClient(), oidcUsers);
    }

    @Bean
    public RememberMeAuthenticationProvider rememberMeAuthenticationProvider(UserDetailsService userDetailsService, UserCredentialService userCredentialService) {
        return new MfaAwareRememberMeAuthenticationProvider(rememberMeKey, userDetailsService, userCredentialService);
    }

    @Bean
    public RememberMeAuthenticationFilter rememberMeAuthenticationFilter(
            AuthenticationManager authenticationManager,
            TokenBasedRememberMeServices rememberMeServices,
            MfaRedirectAuthenticationSuccessHandler successHandler
    ) {
        RememberMeAuthenticationFilter rememberMeAuthenticationFilter = new RememberMeAuthenticationFilter(authenticationManager, rememberMeServices);
        rememberMeAuthenticationFilter.setAuthenticationSuccessHandler(successHandler);
        return rememberMeAuthenticationFilter;
    }

    @Bean
    public TokenBasedRememberMeServices rememberMeServices(UserDetailsService userDetailsService) {
        TokenBasedRememberMeServices services = new TokenBasedRememberMeServices(
                rememberMeKey, userDetailsService, RememberMeTokenAlgorithm.SHA256);
        services.setAlwaysRemember(false);
        services.setTokenValiditySeconds(rememberMeTokenValiditySeconds);
        return services;
    }

    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> jwtTokenCustomizer(UserCredentialRepository userCredentialRepository) {
        return context -> {
            Authentication principal = context.getPrincipal();
            Set<String> roles = principal.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .map(String::toUpperCase)
                    .collect(Collectors.toSet());

            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                context.getClaims().claim("roles", roles);
            } else if (OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue())) {
                // The id_token is bff-server's login marker: /api/auth/status answers from
                // these claims. A guest principal has no user_credential row, so its
                // id_token simply carries no userGUID claim.
                String email = principal.getName();
                context.getClaims().claim("email", email);
                context.getClaims().claim("roles", roles);
                userCredentialRepository.findByEmail(email)
                        .ifPresent(credential -> context.getClaims().claim("userGUID", credential.userGuid()));
            }
        };
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();

        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();

        RSAKey rsaKey = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(UUID.randomUUID().toString())
                .build();

        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    @Bean
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(
            @Value("${auth-server.issuer:}") String issuer) {
        AuthorizationServerSettings.Builder settings = AuthorizationServerSettings.builder();
        if (StringUtils.hasText(issuer)) {
            settings.issuer(issuer);
        }
        return settings.build();
    }

    @Bean
    public InMemoryOneTimePinService inMemoryOneTimePinService() {
        return new InMemoryOneTimePinService();
    }

    @Bean
    public JdbcOneTimeTokenService jdbcOneTimeTokenService(DataSource dataSource) {
        return new JdbcOneTimeTokenService(new JdbcTemplate(dataSource));
    }

    @Bean
    public JwtEncoder jwtEncoder(JWKSource<SecurityContext> jwkSource) {
        return new NimbusJwtEncoder(jwkSource);
    }}
