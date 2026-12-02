package com.glazr.authentication.infrastructure;

import com.glazr.authentication.application.AuthenticatedUser;
import com.glazr.shared.api.SecurityProblemWriter;
import com.glazr.user.infrastructure.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ActiveUserSessionFilterTest {
    private static final long AUTHENTICATED_VERSION = 7L;

    private final UserRepository users = mock(UserRepository.class);
    private final SecurityProblemWriter problems = mock(SecurityProblemWriter.class);
    private final ActiveUserSessionFilter filter = new ActiveUserSessionFilter(users, problems);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void retainsSessionPrincipalWhenUserIsActiveAndAuthorizationVersionMatches() throws Exception {
        var user = authenticate();
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        when(users.findActiveAuthorizationVersionById(user.id())).thenReturn(Optional.of(AUTHENTICATED_VERSION));
        var chain = mock(FilterChain.class);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertSame(authentication, SecurityContextHolder.getContext().getAuthentication());
        verify(users).findActiveAuthorizationVersionById(user.id());
        verifyNoMoreInteractions(users);
        verifyNoInteractions(problems);
        verify(chain).doFilter(request, response);
    }

    @Test
    void invalidatesSessionWhenUserIsInactiveOrMissing() throws Exception {
        authenticate();

        assertSessionRejected();
    }

    @Test
    void invalidatesSessionWhenAuthorizationVersionIsStale() throws Exception {
        var user = authenticate();
        when(users.findActiveAuthorizationVersionById(user.id()))
                .thenReturn(Optional.of(AUTHENTICATED_VERSION + 1));

        assertSessionRejected();
        verify(users).findActiveAuthorizationVersionById(user.id());
    }

    private void assertSessionRejected() throws Exception {
        var request = new MockHttpServletRequest();
        var session = (MockHttpSession) request.getSession();
        var chain = mock(FilterChain.class);

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertTrue(session.isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(chain);
        verify(problems).write(eq(request), any(), eq(HttpStatus.UNAUTHORIZED),
                eq("AUTHENTICATION_REQUIRED"), eq("Autenticação necessária"));
    }

    private AuthenticatedUser authenticate() {
        var user = new AuthenticatedUser(UUID.randomUUID(), "user@example.com", "User", true,
                "STANDARD", List.of(), List.of(), List.of("GOOGLE", "PASSWORD"), AUTHENTICATED_VERSION);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(new GlazrUserPrincipal(user), null, List.of()));
        return user;
    }
}
