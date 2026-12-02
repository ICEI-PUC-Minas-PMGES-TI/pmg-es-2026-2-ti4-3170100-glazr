package com.glazr.authentication.infrastructure;

import com.glazr.authentication.application.AuthenticatedUser;
import com.glazr.authentication.application.UserAuthorizationChanged;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserAuthorizationChangedListenerTest {

    private final UserSessionService sessions = mock(UserSessionService.class);
    private final UserAuthorizationChangedListener listener = new UserAuthorizationChangedListener(sessions);

    @AfterEach
    void clearRequestState() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void deletesSessionsForEveryAffectedUser() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        listener.onUserAuthorizationChanged(new UserAuthorizationChanged(Set.of(first, second)));

        verify(sessions).deleteSessions(first);
        verify(sessions).deleteSessions(second);
    }

    @Test
    void invalidatesTheCurrentHttpSessionWhenItsUserIsAffected() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(userId, "person@example.com", "Person", true,
                "EMPLOYEE", List.of(), List.of(), List.of("PASSWORD"), 0L);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new GlazrUserPrincipal(user), null, List.of()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, new MockHttpServletResponse()));

        listener.onUserAuthorizationChanged(UserAuthorizationChanged.forUser(userId));

        verify(sessions).deleteSessions(userId);
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
