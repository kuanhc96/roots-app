package com.roots.authserver.component;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.roots.authserver.principal.CreateAccountPendingAuthenticationToken;
import com.roots.authserver.principal.MfaAuthenticationToken;
import com.roots.authserver.principal.MfaPendingAuthenticationToken;
import com.roots.authserver.principal.PasswordChangePendingAuthenticationToken;
import com.roots.authserver.service.UserCredentialService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class MfaAwareDaoAuthenticationProvider implements AuthenticationProvider {
    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final UserCredentialService userCredentialService;

    @Override
    public Authentication authenticate(Authentication authentication) {
        String username = authentication.getName();
        String presented = authentication.getCredentials().toString();
        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(username);
            if (!passwordEncoder.matches(presented, user.getPassword())) {
                throw new BadCredentialsException("Invalid credentials");
            }

        } catch (UsernameNotFoundException | BadCredentialsException ex) {
            log.warn("Password authentication rejected: provider=password category=invalid_credentials");
            throw ex;
        } catch (AuthenticationException ex) {
            log.warn("Password authentication failed: provider=password category=authentication_error exceptionClass={}",
                    ex.getClass().getSimpleName());
            throw ex;
        } catch (DataAccessException ex) {
            log.error("Password authentication failed: provider=password category=database_error exceptionClass={}",
                    ex.getClass().getSimpleName());
            throw ex;
        }
        String userGuid = userCredentialService.getUserCredentialByEmail(username)
                .map(credential -> credential.userGuid())
                .orElse(null);
        Authentication result;
        String nextStep;
        // Password change takes precedence over email verification and MFA.
        if (userCredentialService.isPasswordChangeRequired(username)) {
            result = new PasswordChangePendingAuthenticationToken(user);
            nextStep = "password_change";
        } else if (!userCredentialService.isEmailVerified(username)) {
            result = new CreateAccountPendingAuthenticationToken(user);
            nextStep = "email_verification";
        } else if (userCredentialService.isMfaEnabled(username)) {
            result = new MfaPendingAuthenticationToken(user);
            nextStep = "mfa";
        } else {
            result = new MfaAuthenticationToken(user, user.getAuthorities());
            nextStep = "authenticated";
        }
        if (userGuid != null) {
            log.info("Password first factor accepted: provider=password userGUID={} nextStep={}",
                    userGuid, nextStep);
        } else {
            log.warn("Password first factor accepted but userGUID is unavailable: provider=password nextStep={}",
                    nextStep);
        }
        return result;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
