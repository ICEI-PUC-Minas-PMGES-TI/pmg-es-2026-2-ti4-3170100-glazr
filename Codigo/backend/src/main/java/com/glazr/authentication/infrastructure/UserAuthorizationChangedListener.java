package com.glazr.authentication.infrastructure;

import com.glazr.authentication.application.UserAuthorizationChanged;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Set;
import java.util.UUID;

@Component
public class UserAuthorizationChangedListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserAuthorizationChangedListener.class);

    private final UserSessionService sessions;

    public UserAuthorizationChangedListener(UserSessionService sessions) {
        this.sessions = sessions;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserAuthorizationChanged(UserAuthorizationChanged event) {
        event.userIds().forEach(this::deleteSessionsSafely);
        invalidateCurrentSessionIfAffected(event.userIds());
    }

    private void deleteSessionsSafely(UUID userId) {
        try {
            sessions.deleteSessions(userId);
        } catch (RuntimeException exception) {
            LOGGER.warn("SESSION_INVALIDATION_FAILED userId={}", userId, exception);
        }
    }

    private void invalidateCurrentSessionIfAffected(Set<UUID> userIds) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof GlazrUserPrincipal principal)
                || !userIds.contains(principal.user().id())
                || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        try {
            HttpSession session = attributes.getRequest().getSession(false);
            if (session != null) session.invalidate();
        } catch (RuntimeException exception) {
            LOGGER.warn("CURRENT_SESSION_INVALIDATION_FAILED", exception);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
