package com.roots.authserver.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;

import com.roots.authserver.enums.SocialProvider;
import com.roots.authserver.exception.SocialLoginException;
import com.roots.authserver.model.SocialBinding;
import com.roots.authserver.model.UserCredential;
import com.roots.authserver.repository.RoleRepository;
import com.roots.authserver.repository.SocialBindingRepository;
import com.roots.authserver.repository.UserCredentialRepository;
import com.roots.authserver.service.SocialLoginService;

@ExtendWith(MockitoExtension.class)
class SocialLoginServiceTest {

    private static final String SUB = "110169484474386276334";
    private static final String EMAIL = "socialuser@example.com";
    private static final String NAME = "Social User";

    @Mock private UserCredentialRepository userCredentialRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private SocialBindingRepository socialBindingRepository;
    @Mock private PasswordEncoder passwordEncoder;

    private SocialLoginService socialLoginService;

    @BeforeEach
    void setUp() {
        socialLoginService = new SocialLoginService(
                userCredentialRepository, roleRepository, socialBindingRepository, passwordEncoder);
    }

    private static OidcIdToken token(String sub, String email, Boolean emailVerified, String name) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("iss", "https://accounts.google.com");
        if (sub != null) claims.put("sub", sub);
        if (email != null) claims.put("email", email);
        if (emailVerified != null) claims.put("email_verified", emailVerified);
        if (name != null) claims.put("name", name);
        return new OidcIdToken("id-token", Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"), claims);
    }

    private static UserCredential credential(long id, String email) {
        return new UserCredential(id, "guid-" + id, email, NAME, "{bcrypt}stored", true, true, false);
    }

    @Test
    void loginWithGoogle_existingBinding_returnsBoundEmailWithoutWriting() {
        when(socialBindingRepository.findBySocialUserId(SUB))
                .thenReturn(Optional.of(new SocialBinding(7L, 42L, SocialProvider.GOOGLE, SUB)));
        when(userCredentialRepository.findById(42L)).thenReturn(Optional.of(credential(42L, EMAIL)));

        String result = socialLoginService.loginWithGoogle(token(SUB, EMAIL, true, NAME));

        assertThat(result).isEqualTo(EMAIL);
        verify(userCredentialRepository, never()).findByEmail(anyString());
        verify(userCredentialRepository, never()).insert(any());
        verifyNoInteractions(roleRepository, passwordEncoder);
        verify(socialBindingRepository, never()).insert(anyLong(), any(), anyString());
    }

    @Test
    void loginWithGoogle_boundSubjectWithChangedEmail_returnsBoundEmail() {
        when(socialBindingRepository.findBySocialUserId(SUB))
                .thenReturn(Optional.of(new SocialBinding(7L, 42L, SocialProvider.GOOGLE, SUB)));
        when(userCredentialRepository.findById(42L)).thenReturn(Optional.of(credential(42L, EMAIL)));

        String result = socialLoginService.loginWithGoogle(token(SUB, "renamed@example.com", true, NAME));

        assertThat(result).isEqualTo(EMAIL);
        verify(userCredentialRepository, never()).findByEmail(anyString());
        verifyNoInteractions(roleRepository, passwordEncoder);
    }

    @Test
    void loginWithGoogle_unboundSubjectWithExistingEmail_linksAccount() {
        when(socialBindingRepository.findBySocialUserId(SUB)).thenReturn(Optional.empty());
        when(userCredentialRepository.findByEmail(EMAIL)).thenReturn(Optional.of(credential(42L, EMAIL)));
        when(userCredentialRepository.findById(42L)).thenReturn(Optional.of(credential(42L, EMAIL)));

        String result = socialLoginService.loginWithGoogle(token(SUB, EMAIL, true, NAME));

        assertThat(result).isEqualTo(EMAIL);
        verify(socialBindingRepository).insert(42L, SocialProvider.GOOGLE, SUB);
        verify(userCredentialRepository, never()).insert(any());
        verifyNoInteractions(roleRepository, passwordEncoder);
    }

    @Test
    void loginWithGoogle_unboundSubjectWithNewEmail_createsAccountRoleAndBinding() {
        when(socialBindingRepository.findBySocialUserId(SUB)).thenReturn(Optional.empty());
        when(userCredentialRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}unusable");
        when(userCredentialRepository.insert(any())).thenReturn(99L);
        when(userCredentialRepository.findById(99L)).thenReturn(Optional.of(credential(99L, EMAIL)));

        String result = socialLoginService.loginWithGoogle(token(SUB, EMAIL, true, NAME));

        assertThat(result).isEqualTo(EMAIL);
        ArgumentCaptor<UserCredential> account = ArgumentCaptor.forClass(UserCredential.class);
        verify(userCredentialRepository).insert(account.capture());
        assertThat(account.getValue().id()).isNull();
        assertThat(account.getValue().userGUID()).isNotBlank();
        assertThat(account.getValue().email()).isEqualTo(EMAIL);
        assertThat(account.getValue().name()).isEqualTo(NAME);
        assertThat(account.getValue().password()).isEqualTo("{bcrypt}unusable");
        assertThat(account.getValue().mfaEnabled()).isTrue();
        assertThat(account.getValue().emailVerified()).isTrue();
        assertThat(account.getValue().passwordChangeRequired()).isFalse();
        ArgumentCaptor<String> password = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder).encode(password.capture());
        assertThat(Base64.getDecoder().decode(password.getValue())).hasSize(32);
        verify(roleRepository).insert(99L, "member");
        verify(socialBindingRepository).insert(99L, SocialProvider.GOOGLE, SUB);
    }

    static Stream<Arguments> missingNames() {
        return Stream.of(Arguments.of((String) null), Arguments.of(""), Arguments.of("  "));
    }

    @ParameterizedTest
    @MethodSource("missingNames")
    void loginWithGoogle_newAccountWithMissingOrBlankName_usesEmail(String name) {
        when(socialBindingRepository.findBySocialUserId(SUB)).thenReturn(Optional.empty());
        when(userCredentialRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("{bcrypt}unusable");
        when(userCredentialRepository.insert(any())).thenReturn(99L);
        when(userCredentialRepository.findById(99L)).thenReturn(Optional.of(credential(99L, EMAIL)));

        socialLoginService.loginWithGoogle(token(SUB, EMAIL, true, name));

        ArgumentCaptor<UserCredential> account = ArgumentCaptor.forClass(UserCredential.class);
        verify(userCredentialRepository).insert(account.capture());
        assertThat(account.getValue().name()).isEqualTo(EMAIL);
    }

    static Stream<Arguments> missingRequiredClaims() {
        return Stream.of(
                Arguments.of(null, EMAIL),
                Arguments.of("", EMAIL),
                Arguments.of("  ", EMAIL),
                Arguments.of(SUB, null),
                Arguments.of(SUB, ""),
                Arguments.of(SUB, "  "));
    }

    @ParameterizedTest
    @MethodSource("missingRequiredClaims")
    void loginWithGoogle_missingOrBlankRequiredClaim_rejectsBeforeLookup(String sub, String email) {
        OidcIdToken idToken = token(sub, email, true, NAME);

        assertThatThrownBy(() -> socialLoginService.loginWithGoogle(idToken))
                .isInstanceOf(SocialLoginException.class)
                .hasMessageContaining("missing");
        verifyNoInteractions(socialBindingRepository, userCredentialRepository, roleRepository, passwordEncoder);
    }

    static Stream<Arguments> unverifiedEmailClaims() {
        return Stream.of(Arguments.of(false), Arguments.of((Boolean) null));
    }

    @ParameterizedTest
    @MethodSource("unverifiedEmailClaims")
    void loginWithGoogle_emailNotVerified_rejectsBeforeLookup(Boolean emailVerified) {
        OidcIdToken idToken = token(SUB, EMAIL, emailVerified, NAME);

        assertThatThrownBy(() -> socialLoginService.loginWithGoogle(idToken))
                .isInstanceOf(SocialLoginException.class)
                .hasMessageContaining("unverified");
        verifyNoInteractions(socialBindingRepository, userCredentialRepository, roleRepository, passwordEncoder);
    }

    @Test
    void loginWithGoogle_bindingReferencesMissingAccount_rejectsWithoutEmailFallback() {
        when(socialBindingRepository.findBySocialUserId(SUB))
                .thenReturn(Optional.of(new SocialBinding(7L, 42L, SocialProvider.GOOGLE, SUB)));
        when(userCredentialRepository.findById(42L)).thenReturn(Optional.empty());
        OidcIdToken idToken = token(SUB, EMAIL, true, NAME);

        assertThatThrownBy(() -> socialLoginService.loginWithGoogle(idToken))
                .isInstanceOf(SocialLoginException.class)
                .hasMessageContaining("Social binding 7");
        verify(userCredentialRepository, never()).findByEmail(anyString());
        verifyNoInteractions(roleRepository, passwordEncoder);
    }

    @Test
    void loginWithGoogle_bindingInsertFails_propagatesRepositoryError() {
        when(socialBindingRepository.findBySocialUserId(SUB)).thenReturn(Optional.empty());
        when(userCredentialRepository.findByEmail(EMAIL)).thenReturn(Optional.of(credential(42L, EMAIL)));
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("duplicate"))
                .when(socialBindingRepository).insert(42L, SocialProvider.GOOGLE, SUB);
        OidcIdToken idToken = token(SUB, EMAIL, true, NAME);

        assertThatThrownBy(() -> socialLoginService.loginWithGoogle(idToken))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("duplicate");
    }
}
