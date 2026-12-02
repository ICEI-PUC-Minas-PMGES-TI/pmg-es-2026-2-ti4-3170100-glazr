package com.glazr.google.application;

import com.glazr.authentication.application.AuthenticatedUser;
import com.glazr.authentication.application.AuthenticatedUserFactory;
import com.glazr.credential.application.AuthenticationMethodResolver;
import com.glazr.credential.infrastructure.ExternalIdentityEntity;
import com.glazr.credential.infrastructure.ExternalIdentityRepository;
import com.glazr.invitation.domain.InvitationStatus;
import com.glazr.invitation.infrastructure.EmployeeInvitationEntity;
import com.glazr.invitation.infrastructure.EmployeeInvitationRepository;
import com.glazr.shared.exception.ApplicationException;
import com.glazr.user.domain.AccountType;
import com.glazr.user.domain.EmailAddress;
import com.glazr.user.infrastructure.UserEntity;
import com.glazr.user.infrastructure.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@Service
public class GoogleIdentityService {
    private final UserRepository users;
    private final ExternalIdentityRepository identities;
    private final AuthenticationMethodResolver authenticationMethods;
    private final EmployeeInvitationRepository invitations;
    private final Clock clock;

    public GoogleIdentityService(UserRepository users, ExternalIdentityRepository identities,
                                 AuthenticationMethodResolver authenticationMethods,
                                 EmployeeInvitationRepository invitations, Clock clock) {
        this.users = users;
        this.identities = identities;
        this.authenticationMethods = authenticationMethods;
        this.invitations = invitations;
        this.clock = clock;
    }

    @Transactional
    public AuthenticatedUser authenticate(String subject, String claimedEmail, boolean emailVerified,
                                          UUID invitationId, UUID expectedUserId) {
        if (!emailVerified || subject == null || subject.isBlank()) throw authenticationFailed();
        String email = EmailAddress.normalize(claimedEmail);
        var now = clock.instant();
        ExternalIdentityEntity identity = identities
                .findByProviderAndSubjectForUpdate(ExternalIdentityEntity.GOOGLE, subject).orElse(null);
        UserEntity user;
        EmployeeInvitationEntity invitation;
        if (identity != null) {
            user = requireEligibleLocked(identity.getUserId());
            if (!user.getEmail().equals(email)) throw emailMismatch();
            if (expectedUserId != null && !expectedUserId.equals(user.getId())) throw alreadyLinked();
            invitation = lockInvitationIfPresent(invitationId);
            validateInvitation(user.getId(), invitation);
        } else {
            EmployeeInvitationEntity observedInvitation = findInvitationIfPresent(invitationId);
            user = resolveExpectedUser(email, observedInvitation, expectedUserId);
            invitation = lockInvitationIfPresent(invitationId);
            validateInvitation(user.getId(), invitation);
            ExternalIdentityEntity existingForUser = identities
                    .findByUserIdAndProviderForUpdate(user.getId(), ExternalIdentityEntity.GOOGLE).orElse(null);
            if (existingForUser != null && !existingForUser.getSubject().equals(subject)) throw alreadyLinked();
            if (existingForUser == null) {
                try {
                    identity = identities.saveAndFlush(
                            ExternalIdentityEntity.linkGoogle(user.getId(), subject, email, now));
                } catch (DataIntegrityViolationException exception) {
                    throw alreadyLinked();
                }
            } else {
                identity = existingForUser;
            }
        }
        identity.recordLogin(now);
        consumeInvitation(user.getId(), invitation, now);
        return AuthenticatedUserFactory.from(user, authenticationMethods.resolve(user.getId()));
    }

    private EmployeeInvitationEntity findInvitationIfPresent(UUID invitationId) {
        return invitationId == null ? null : invitations.findById(invitationId)
                .orElseThrow(this::authenticationFailed);
    }

    private EmployeeInvitationEntity lockInvitationIfPresent(UUID invitationId) {
        return invitationId == null ? null : invitations.findByIdForUpdate(invitationId)
                .orElseThrow(this::authenticationFailed);
    }

    private UserEntity resolveExpectedUser(String email, EmployeeInvitationEntity invitation, UUID expectedUserId) {
        UUID targetId = expectedUserId;
        if (invitation != null) {
            if (invitation.statusAt(clock.instant()) != InvitationStatus.PENDING) throw authenticationFailed();
            targetId = invitation.getUserId();
        }
        UserEntity user;
        if (targetId != null) {
            user = requireEligibleLocked(targetId);
        } else {
            UserEntity observed = users.findByEmailIgnoreCase(email)
                    .orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "GOOGLE_LOGIN_NOT_REGISTERED",
                            "Conta Google não cadastrada"));
            user = requireEligibleLocked(observed.getId());
        }
        if (!user.getEmail().equals(email)) throw emailMismatch();
        return user;
    }

    private void validateInvitation(UUID userId, EmployeeInvitationEntity invitation) {
        if (invitation != null
                && (!invitation.getUserId().equals(userId)
                || invitation.statusAt(clock.instant()) != InvitationStatus.PENDING)) {
            throw authenticationFailed();
        }
    }

    private void consumeInvitation(UUID userId, EmployeeInvitationEntity invitation, java.time.Instant now) {
        if (invitation != null) {
            validateInvitation(userId, invitation);
            invitation.consume(now);
        }
    }

    private UserEntity requireEligibleLocked(UUID id) {
        UserEntity user = users.findByIdForUpdate(id).orElseThrow(this::authenticationFailed);
        if (!user.isActive() || user.getAccountType() != AccountType.EMPLOYEE) throw authenticationFailed();
        return user;
    }

    private ApplicationException emailMismatch() {
        return error(HttpStatus.FORBIDDEN, "GOOGLE_EMAIL_MISMATCH", "O e-mail Google não corresponde à conta");
    }

    private ApplicationException alreadyLinked() {
        return error(HttpStatus.CONFLICT, "GOOGLE_IDENTITY_ALREADY_LINKED", "Identidade Google já vinculada");
    }

    private ApplicationException authenticationFailed() {
        return error(HttpStatus.UNAUTHORIZED, "GOOGLE_AUTHENTICATION_FAILED", "Autenticação Google recusada");
    }

    private ApplicationException error(HttpStatus status, String code, String message) {
        return new ApplicationException(status, code, message);
    }
}
