package com.glazr.user.application;

import com.glazr.accessprofile.infrastructure.AccessProfileEntity;
import com.glazr.accessprofile.infrastructure.AccessProfileRepository;
import com.glazr.authentication.application.UserAuthorizationChanged;
import com.glazr.credential.application.AuthenticationMethodResolver;
import com.glazr.credential.application.TemporaryTokenService;
import com.glazr.credential.infrastructure.ExternalIdentityRepository;
import com.glazr.credential.infrastructure.PasswordCredentialRepository;
import com.glazr.credential.infrastructure.PasswordResetEntity;
import com.glazr.credential.infrastructure.PasswordResetRepository;
import com.glazr.invitation.infrastructure.EmployeeInvitationEntity;
import com.glazr.invitation.infrastructure.EmployeeInvitationRepository;
import com.glazr.user.api.CreateUserRequest;
import com.glazr.user.api.UpdateUserRequest;
import com.glazr.user.infrastructure.UserEntity;
import com.glazr.user.infrastructure.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserManagementServiceTest {

    @Test
    void createsAUserWithAnInvitationAndWithoutAnInitialPassword() {
        Instant now = Instant.parse("2026-08-30T12:00:00Z");
        UserRepository users = mock(UserRepository.class);
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        PasswordCredentialRepository credentials = mock(PasswordCredentialRepository.class);
        ExternalIdentityRepository externalIdentities = mock(ExternalIdentityRepository.class);
        EmployeeInvitationRepository invitations = mock(EmployeeInvitationRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AccessProfileEntity profile = AccessProfileEntity.create("Operador", null, Set.of(), now);
        when(users.findByEmailIgnoreCase("operator@glazr.local")).thenReturn(Optional.empty());
        when(profiles.findAllById(Set.of(profile.getId()))).thenReturn(List.of(profile));
        when(users.saveAndFlush(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(invitations.save(any(EmployeeInvitationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UserManagementService service = new UserManagementService(
                users, profiles, new AuthenticationMethodResolver(credentials, externalIdentities), invitations,
                mock(PasswordResetRepository.class), new TemporaryTokenService(), events,
                mock(AdministratorGuard.class), Clock.fixed(now, ZoneOffset.UTC), Duration.ofHours(48));

        var created = service.create(new CreateUserRequest(
                " Operator@Glazr.Local ", "Operador", Set.of(profile.getId())), UUID.randomUUID());

        assertThat(created.email()).isEqualTo("operator@glazr.local");
        assertThat(created.accessProfiles()).extracting("id").containsExactly(profile.getId());
        assertThat(created.invitationStatus()).isEqualTo("PENDING");
        assertThat(created.authenticationMethods()).isEmpty();
    }

    @Test
    void profileReplacementPublishesSessionInvalidationForTheUser() {
        Instant now = Instant.parse("2026-08-30T12:00:00Z");
        UserRepository users = mock(UserRepository.class);
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        AuthenticationMethodResolver authenticationMethods = mock(AuthenticationMethodResolver.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AccessProfileEntity original = AccessProfileEntity.create("Original", null, Set.of(), now);
        AccessProfileEntity replacement = AccessProfileEntity.create("Novo", null, Set.of(), now);
        UserEntity user = UserEntity.createEmployee("person@example.com", "Person", Set.of(original), now);
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(profiles.findAllById(Set.of(replacement.getId()))).thenReturn(List.of(replacement));
        when(users.saveAndFlush(user)).thenReturn(user);
        when(authenticationMethods.resolve(user.getId())).thenReturn(List.of());
        UserManagementService service = new UserManagementService(
                users, profiles, authenticationMethods, mock(EmployeeInvitationRepository.class),
                mock(PasswordResetRepository.class), mock(TemporaryTokenService.class), events, mock(AdministratorGuard.class),
                Clock.fixed(now, ZoneOffset.UTC), Duration.ofHours(48));

        service.update(user.getId(), new UpdateUserRequest(null, null, Set.of(replacement.getId())));

        ArgumentCaptor<UserAuthorizationChanged> event = ArgumentCaptor.forClass(UserAuthorizationChanged.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().userIds()).containsExactly(user.getId());
        assertThat(user.getAuthorizationVersion()).isEqualTo(1L);
    }

    @Test
    void emailChangeRevokesPendingInvitationAndReset() {
        Instant now = Instant.parse("2026-08-30T12:00:00Z");
        UserRepository users = mock(UserRepository.class);
        EmployeeInvitationRepository invitations = mock(EmployeeInvitationRepository.class);
        PasswordResetRepository resets = mock(PasswordResetRepository.class);
        AuthenticationMethodResolver authenticationMethods = mock(AuthenticationMethodResolver.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AccessProfileEntity profile = AccessProfileEntity.create("Operador", null, Set.of(), now);
        UserEntity user = UserEntity.createEmployee("old@example.com", "Person", Set.of(profile), now);
        EmployeeInvitationEntity invitation = EmployeeInvitationEntity.create(
                user.getId(), UUID.randomUUID(), "a".repeat(64), now.plus(Duration.ofHours(48)), now);
        PasswordResetEntity reset = PasswordResetEntity.create(
                user.getId(), "b".repeat(64), now.plus(Duration.ofMinutes(30)), now);
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
        when(users.saveAndFlush(user)).thenReturn(user);
        when(invitations.findUsableByUserIdForUpdate(user.getId())).thenReturn(Optional.of(invitation));
        when(invitations.findFirstByUserIdOrderByCreatedAtDesc(user.getId())).thenReturn(Optional.of(invitation));
        when(resets.findUsableByUserIdForUpdate(user.getId())).thenReturn(Optional.of(reset));
        when(authenticationMethods.resolve(user.getId())).thenReturn(List.of());
        UserManagementService service = new UserManagementService(
                users, mock(AccessProfileRepository.class), authenticationMethods, invitations, resets,
                mock(TemporaryTokenService.class), events, mock(AdministratorGuard.class),
                Clock.fixed(now, ZoneOffset.UTC), Duration.ofHours(48));

        var response = service.update(user.getId(),
                new UpdateUserRequest(" NEW@example.com ", null, null));

        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(response.invitationStatus()).isEqualTo("REVOKED");
        assertThat(invitation.getRevokedAt()).isEqualTo(now);
        assertThat(reset.getRevokedAt()).isEqualTo(now);
        assertThat(user.getAuthorizationVersion()).isEqualTo(1L);
        ArgumentCaptor<UserAuthorizationChanged> event = ArgumentCaptor.forClass(UserAuthorizationChanged.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().userIds()).containsExactly(user.getId());
    }
}
