package com.glazr.google.application;

import com.glazr.accessprofile.infrastructure.AccessProfileEntity;
import com.glazr.credential.application.AuthenticationMethodResolver;
import com.glazr.credential.infrastructure.ExternalIdentityEntity;
import com.glazr.credential.infrastructure.ExternalIdentityRepository;
import com.glazr.credential.infrastructure.PasswordCredentialRepository;
import com.glazr.invitation.infrastructure.EmployeeInvitationEntity;
import com.glazr.invitation.infrastructure.EmployeeInvitationRepository;
import com.glazr.user.infrastructure.UserEntity;
import com.glazr.user.infrastructure.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.mockito.InOrder;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GoogleIdentityServiceTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void consumesInvitationWithASingleLockedLookup(boolean alreadyLinked) {
        Instant now = Instant.parse("2026-08-31T12:00:00Z");
        UserEntity user = UserEntity.createEmployee("person@example.com", "Person",
                Set.of(AccessProfileEntity.create("Operador", null, Set.of(), now)), now);
        EmployeeInvitationEntity invitation = EmployeeInvitationEntity.create(user.getId(), UUID.randomUUID(),
                "a".repeat(64), now.plusSeconds(3600), now);
        UserRepository users = mock(UserRepository.class);
        ExternalIdentityRepository identities = mock(ExternalIdentityRepository.class);
        EmployeeInvitationRepository invitations = mock(EmployeeInvitationRepository.class);
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(invitations.findById(invitation.getId())).thenReturn(Optional.of(invitation));
        when(invitations.findByIdForUpdate(invitation.getId())).thenReturn(Optional.of(invitation));
        when(identities.existsByUserIdAndProvider(user.getId(), ExternalIdentityEntity.GOOGLE)).thenReturn(true);
        if (alreadyLinked) {
            when(identities.findByProviderAndSubjectForUpdate(ExternalIdentityEntity.GOOGLE, "google-sub"))
                    .thenReturn(Optional.of(ExternalIdentityEntity.linkGoogle(
                            user.getId(), "google-sub", user.getEmail(), now)));
        } else {
            when(identities.saveAndFlush(any(ExternalIdentityEntity.class))).thenAnswer(call -> call.getArgument(0));
        }
        GoogleIdentityService service = new GoogleIdentityService(users, identities,
                new AuthenticationMethodResolver(mock(PasswordCredentialRepository.class), identities),
                invitations, Clock.fixed(now, ZoneOffset.UTC));

        var authenticated = service.authenticate("google-sub", user.getEmail(), true, invitation.getId(), null);

        assertThat(authenticated.id()).isEqualTo(user.getId());
        assertThat(invitation.getConsumedAt()).isEqualTo(now);
        if (!alreadyLinked) verify(invitations).findById(invitation.getId());
        verify(invitations).findByIdForUpdate(invitation.getId());
        verifyNoMoreInteractions(invitations);
        InOrder locks = inOrder(users, invitations);
        locks.verify(users).findByIdForUpdate(user.getId());
        locks.verify(invitations).findByIdForUpdate(invitation.getId());
    }

    @Test
    void linksGoogleToThePreexistingEmployeeWithoutCreatingAnotherUser() {
        Instant now = Instant.parse("2026-08-31T12:00:00Z");
        UserEntity user = UserEntity.createEmployee("person@example.com", "Person",
                Set.of(AccessProfileEntity.create("Operador", null, Set.of(), now)), now);
        UserRepository users = mock(UserRepository.class);
        ExternalIdentityRepository identities = mock(ExternalIdentityRepository.class);
        PasswordCredentialRepository passwords = mock(PasswordCredentialRepository.class);
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(identities.findByProviderAndSubjectForUpdate(ExternalIdentityEntity.GOOGLE, "google-sub"))
                .thenReturn(Optional.empty());
        when(identities.findByUserIdAndProviderForUpdate(user.getId(), ExternalIdentityEntity.GOOGLE))
                .thenReturn(Optional.empty());
        when(identities.saveAndFlush(any(ExternalIdentityEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(identities.existsByUserIdAndProvider(user.getId(), ExternalIdentityEntity.GOOGLE)).thenReturn(true);
        GoogleIdentityService service = new GoogleIdentityService(users, identities,
                new AuthenticationMethodResolver(passwords, identities),
                mock(EmployeeInvitationRepository.class), Clock.fixed(now, ZoneOffset.UTC));

        var authenticated = service.authenticate("google-sub", "PERSON@example.com", true, null, null);

        assertThat(authenticated.id()).isEqualTo(user.getId());
        assertThat(authenticated.authenticationMethods()).containsExactly("GOOGLE");
        verify(identities).saveAndFlush(any(ExternalIdentityEntity.class));
    }

    @Test
    void concurrentGoogleLinkCollisionUsesStableConflictCode() {
        Instant now = Instant.parse("2026-08-31T12:00:00Z");
        UserEntity user = UserEntity.createEmployee("person@example.com", "Person",
                Set.of(AccessProfileEntity.create("Operador", null, Set.of(), now)), now);
        UserRepository users = mock(UserRepository.class);
        ExternalIdentityRepository identities = mock(ExternalIdentityRepository.class);
        when(users.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(identities.findByProviderAndSubjectForUpdate(ExternalIdentityEntity.GOOGLE, "google-sub"))
                .thenReturn(Optional.empty());
        when(identities.findByUserIdAndProviderForUpdate(user.getId(), ExternalIdentityEntity.GOOGLE))
                .thenReturn(Optional.empty());
        when(identities.saveAndFlush(any(ExternalIdentityEntity.class)))
                .thenThrow(new DataIntegrityViolationException("concurrent identity"));
        GoogleIdentityService service = new GoogleIdentityService(users, identities,
                new AuthenticationMethodResolver(mock(PasswordCredentialRepository.class), identities),
                mock(EmployeeInvitationRepository.class), Clock.fixed(now, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.authenticate("google-sub", user.getEmail(), true, null, null))
                .isInstanceOfSatisfying(com.glazr.shared.exception.ApplicationException.class,
                        exception -> assertThat(exception.code()).isEqualTo("GOOGLE_IDENTITY_ALREADY_LINKED"));
    }
}
