package com.glazr.credential.application;

import com.glazr.credential.domain.AuthenticationMethod;
import com.glazr.credential.infrastructure.ExternalIdentityEntity;
import com.glazr.credential.infrastructure.ExternalIdentityRepository;
import com.glazr.credential.infrastructure.PasswordCredentialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthenticationMethodResolverTest {

    private final UUID userId = UUID.randomUUID();
    private PasswordCredentialRepository passwords;
    private ExternalIdentityRepository externalIdentities;
    private AuthenticationMethodResolver resolver;

    @BeforeEach
    void setUp() {
        passwords = mock(PasswordCredentialRepository.class);
        externalIdentities = mock(ExternalIdentityRepository.class);
        resolver = new AuthenticationMethodResolver(passwords, externalIdentities);
    }

    @Test
    void resolvesPasswordOnly() {
        when(passwords.existsById(userId)).thenReturn(true);

        assertThat(resolver.resolve(userId)).containsExactly(AuthenticationMethod.PASSWORD);
    }

    @Test
    void resolvesGoogleOnly() {
        when(externalIdentities.existsByUserIdAndProvider(userId, ExternalIdentityEntity.GOOGLE)).thenReturn(true);

        assertThat(resolver.resolve(userId)).containsExactly(AuthenticationMethod.GOOGLE);
    }

    @Test
    void resolvesBothMethodsInStableOrder() {
        when(passwords.existsById(userId)).thenReturn(true);
        when(externalIdentities.existsByUserIdAndProvider(userId, ExternalIdentityEntity.GOOGLE)).thenReturn(true);

        assertThat(resolver.resolve(userId)).containsExactly(AuthenticationMethod.PASSWORD, AuthenticationMethod.GOOGLE);
    }

    @Test
    void resolvesNoMethods() {
        assertThat(resolver.resolve(userId)).isEmpty();
    }
}
