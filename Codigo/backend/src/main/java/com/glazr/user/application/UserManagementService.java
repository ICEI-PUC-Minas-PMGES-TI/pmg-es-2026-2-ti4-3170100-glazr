package com.glazr.user.application;

import com.glazr.accessprofile.infrastructure.AccessProfileEntity;
import com.glazr.accessprofile.infrastructure.AccessProfileRepository;
import com.glazr.authentication.application.UserAuthorizationChanged;
import com.glazr.credential.application.AuthenticationMethodResolver;
import com.glazr.credential.application.TemporaryTokenService;
import com.glazr.credential.infrastructure.PasswordResetRepository;
import com.glazr.invitation.application.InvitationDeliveryRequested;
import com.glazr.invitation.infrastructure.EmployeeInvitationEntity;
import com.glazr.invitation.infrastructure.EmployeeInvitationRepository;
import com.glazr.mail.application.EmployeeInvitationMessage;
import com.glazr.shared.exception.ConflictException;
import com.glazr.shared.exception.ResourceNotFoundException;
import com.glazr.user.api.CreateUserRequest;
import com.glazr.user.api.UpdateUserRequest;
import com.glazr.user.api.UserResponse;
import com.glazr.user.domain.EmailAddress;
import com.glazr.user.infrastructure.UserEntity;
import com.glazr.user.infrastructure.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class UserManagementService {

    private final UserRepository users;
    private final AccessProfileRepository profiles;
    private final AuthenticationMethodResolver authenticationMethods;
    private final EmployeeInvitationRepository invitations;
    private final PasswordResetRepository resets;
    private final TemporaryTokenService tokens;
    private final ApplicationEventPublisher events;
    private final AdministratorGuard administratorGuard;
    private final Clock clock;
    private final Duration invitationTtl;

    public UserManagementService(UserRepository users, AccessProfileRepository profiles,
                                 AuthenticationMethodResolver authenticationMethods,
                                 EmployeeInvitationRepository invitations, PasswordResetRepository resets,
                                 TemporaryTokenService tokens,
                                 ApplicationEventPublisher events, AdministratorGuard administratorGuard,
                                 Clock clock,
                                 @Value("${glazr.invitation-ttl:48h}") Duration invitationTtl) {
        this.users = users;
        this.profiles = profiles;
        this.authenticationMethods = authenticationMethods;
        this.invitations = invitations;
        this.resets = resets;
        this.tokens = tokens;
        this.events = events;
        this.administratorGuard = administratorGuard;
        this.clock = clock;
        this.invitationTtl = invitationTtl;
    }

    @PreAuthorize("hasAuthority('USER_CREATE') and hasAuthority('ACCESS_PROFILE_ASSIGN')")
    @Transactional
    public UserResponse create(CreateUserRequest request, UUID createdByUserId) {
        String email = EmailAddress.normalize(request.email());
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("DUPLICATE_EMAIL", "Já existe um usuário com este e-mail");
        }
        Set<AccessProfileEntity> resolvedProfiles = resolveProfiles(request.accessProfileIds());
        var now = clock.instant();
        UserEntity user = UserEntity.createEmployee(email, request.displayName(), resolvedProfiles, now);
        users.saveAndFlush(user);
        var token = tokens.generate();
        EmployeeInvitationEntity invitation = invitations.save(EmployeeInvitationEntity.create(
                user.getId(), createdByUserId, token.hash(), now.plus(invitationTtl), now));
        events.publishEvent(new InvitationDeliveryRequested(invitation.getId(),
                new EmployeeInvitationMessage(user.getEmail(), user.getDisplayName(), token.rawValue(),
                        invitation.getExpiresAt())));
        return toResponse(user, invitation);
    }

    @PreAuthorize("hasAuthority('USER_READ')")
    @Transactional(readOnly = true)
    public Page<UserResponse> list(String query, Boolean active, Pageable pageable) {
        String normalizedQuery = query == null || query.isBlank() ? "" : query.strip();
        return users.search(normalizedQuery, active, pageable).map(this::toResponse);
    }

    @PreAuthorize("hasAuthority('USER_READ')")
    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return toResponse(requireUser(id));
    }

    @PreAuthorize("hasAuthority('USER_UPDATE') and (#request.accessProfileIds() == null or hasAuthority('ACCESS_PROFILE_ASSIGN'))")
    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request) {
        UserEntity user = requireUserForUpdate(id);
        Set<UUID> previousProfileIds = profileIds(user.getAccessProfiles());
        Set<AccessProfileEntity> resolved = request.accessProfileIds() == null ? null : resolveProfiles(request.accessProfileIds());
        if (resolved != null) {
            boolean retainsAdmin = resolved.stream().anyMatch(p -> AccessProfileEntity.ADMINISTRATOR_ID.equals(p.getId()));
            administratorGuard.assertMayReplaceProfiles(user, retainsAdmin);
        }
        String normalizedEmail = request.email() == null ? null : EmailAddress.normalize(request.email());
        if (normalizedEmail != null) {
            users.findByEmailIgnoreCase(normalizedEmail)
                    .filter(existing -> !existing.getId().equals(id))
                    .ifPresent(existing -> { throw new ConflictException("DUPLICATE_EMAIL", "Já existe um usuário com este e-mail"); });
        }
        boolean emailChanged = normalizedEmail != null && !normalizedEmail.equals(user.getEmail());
        boolean profilesChanged = resolved != null && !previousProfileIds.equals(profileIds(resolved));
        var now = clock.instant();
        user.update(normalizedEmail, request.displayName(), resolved, now);
        if (emailChanged || profilesChanged) user.rotateAuthorizationVersion(now);
        UserEntity saved = users.saveAndFlush(user);
        if (emailChanged) {
            invitations.findUsableByUserIdForUpdate(id).ifPresent(invitation -> invitation.revoke(now));
            resets.findUsableByUserIdForUpdate(id).ifPresent(reset -> reset.revoke(now));
        }
        if (emailChanged || profilesChanged) events.publishEvent(UserAuthorizationChanged.forUser(id));
        return toResponse(saved);
    }

    @PreAuthorize("hasAuthority('USER_STATUS_UPDATE')")
    @Transactional
    public UserResponse updateStatus(UUID id, boolean active) {
        UserEntity user = requireUserForUpdate(id);
        if (!active) administratorGuard.assertMayDeactivate(user);
        boolean statusChanged = user.isActive() != active;
        var now = clock.instant();
        user.updateStatus(active, now);
        if (statusChanged) user.rotateAuthorizationVersion(now);
        UserResponse response = toResponse(users.saveAndFlush(user));
        if (statusChanged) events.publishEvent(UserAuthorizationChanged.forUser(id));
        return response;
    }

    private UserEntity requireUser(UUID id) {
        return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("Usuário"));
    }

    private UserEntity requireUserForUpdate(UUID id) {
        return users.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Usuário"));
    }

    private UserResponse toResponse(UserEntity user) {
        return toResponse(user, invitations.findFirstByUserIdOrderByCreatedAtDesc(user.getId()).orElse(null));
    }

    private UserResponse toResponse(UserEntity user, EmployeeInvitationEntity invitation) {
        java.util.List<String> methods = authenticationMethods.resolve(user.getId()).stream().map(Enum::name).toList();
        return UserResponse.from(user, methods,
                invitation == null ? null : invitation.statusAt(clock.instant()).name(),
                invitation == null ? null : invitation.getExpiresAt(),
                invitation == null ? null : invitation.getDeliveryStatus().name());
    }

    private Set<UUID> profileIds(Set<AccessProfileEntity> profiles) {
        return profiles.stream().map(AccessProfileEntity::getId).collect(java.util.stream.Collectors.toSet());
    }

    private Set<AccessProfileEntity> resolveProfiles(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) throw new IllegalArgumentException("Ao menos um perfil é obrigatório");
        Set<AccessProfileEntity> result = new HashSet<>(profiles.findAllById(ids));
        if (result.size() != ids.size() || result.stream().anyMatch(profile -> !profile.isActive())) {
            throw new IllegalArgumentException("Um ou mais perfis são inexistentes ou inativos");
        }
        return result;
    }
}
