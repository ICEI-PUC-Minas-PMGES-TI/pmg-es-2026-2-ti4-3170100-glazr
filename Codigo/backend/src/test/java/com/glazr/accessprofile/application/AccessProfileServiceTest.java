package com.glazr.accessprofile.application;

import com.glazr.accessprofile.api.AccessProfileRequest;
import com.glazr.accessprofile.infrastructure.AccessProfileEntity;
import com.glazr.accessprofile.infrastructure.AccessProfileRepository;
import com.glazr.authentication.application.UserAuthorizationChanged;
import com.glazr.permission.infrastructure.PermissionEntity;
import com.glazr.permission.infrastructure.PermissionRepository;
import com.glazr.shared.exception.ConflictException;
import com.glazr.user.infrastructure.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccessProfileServiceTest {

    private final Instant now = Instant.parse("2026-08-30T12:00:00Z");
    private final PermissionEntity userRead = new PermissionEntity("USER_READ", "USER", "Consultar usuários");
    private final PermissionEntity permissionRead = new PermissionEntity(
            "PERMISSION_READ", "PERMISSION", "Consultar permissões");

    @Test
    void protectsTheSystemAdministratorProfileFromOrdinaryUpdates() {
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        AccessProfileEntity administrator = mock(AccessProfileEntity.class);
        when(administrator.isSystemProfile()).thenReturn(true);
        when(profiles.findById(AccessProfileEntity.ADMINISTRATOR_ID)).thenReturn(Optional.of(administrator));
        AccessProfileService service = new AccessProfileService(
                profiles, mock(PermissionRepository.class), mock(UserRepository.class),
                mock(ApplicationEventPublisher.class), Clock.systemUTC());

        AccessProfileRequest request = new AccessProfileRequest(
                "Outro nome", "Tentativa", true, Set.of("USER_READ"));

        assertThatThrownBy(() -> service.replace(AccessProfileEntity.ADMINISTRATOR_ID, request))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("PROTECTED_ACCESS_PROFILE");
    }

    @Test
    void permissionChangesInvalidateSessionsOfUsersWithTheProfile() {
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        PermissionRepository permissions = mock(PermissionRepository.class);
        UserRepository users = mock(UserRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AccessProfileEntity profile = AccessProfileEntity.create("Operador", "Original", Set.of(userRead), now);
        UUID affectedUser = UUID.randomUUID();
        when(profiles.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(permissions.findAllById(any())).thenReturn(List.of(userRead, permissionRead));
        when(profiles.saveAndFlush(profile)).thenReturn(profile);
        when(users.findIdsByAccessProfileId(profile.getId())).thenReturn(List.of(affectedUser));
        AccessProfileService service = new AccessProfileService(
                profiles, permissions, users, events, Clock.fixed(now, ZoneOffset.UTC));

        service.replace(profile.getId(), new AccessProfileRequest(
                "Operador", "Atualizado", true, Set.of("USER_READ", "PERMISSION_READ")));

        ArgumentCaptor<UserAuthorizationChanged> event = ArgumentCaptor.forClass(UserAuthorizationChanged.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().userIds()).containsExactly(affectedUser);
        verify(users).rotateAuthorizationVersionsByProfileId(profile.getId(), now);
    }

    @Test
    void descriptionOnlyChangeDoesNotInvalidateSessions() {
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        PermissionRepository permissions = mock(PermissionRepository.class);
        UserRepository users = mock(UserRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AccessProfileEntity profile = AccessProfileEntity.create("Operador", "Original", Set.of(userRead), now);
        when(profiles.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(permissions.findAllById(any())).thenReturn(List.of(userRead));
        when(profiles.saveAndFlush(profile)).thenReturn(profile);
        AccessProfileService service = new AccessProfileService(
                profiles, permissions, users, events, Clock.fixed(now, ZoneOffset.UTC));

        service.replace(profile.getId(), new AccessProfileRequest(
                "Operador", "Somente descrição mudou", true, Set.of("USER_READ")));

        verify(users, never()).findIdsByAccessProfileId(any());
        verify(users, never()).rotateAuthorizationVersionsByProfileId(any(), any());
        verifyNoInteractions(events);
    }

    @Test
    void rejectsDeletingProfileAssociatedWithUsers() {
        AccessProfileRepository profiles = mock(AccessProfileRepository.class);
        UserRepository users = mock(UserRepository.class);
        AccessProfileEntity profile = AccessProfileEntity.create("Operador", "Original", Set.of(userRead), now);
        when(profiles.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(users.existsByAccessProfilesId(profile.getId())).thenReturn(true);
        AccessProfileService service = new AccessProfileService(
                profiles, mock(PermissionRepository.class), users,
                mock(ApplicationEventPublisher.class), Clock.fixed(now, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.delete(profile.getId()))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("ACCESS_PROFILE_IN_USE");
        verify(profiles, never()).delete(any());
    }
}
