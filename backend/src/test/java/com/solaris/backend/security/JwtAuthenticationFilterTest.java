package com.solaris.backend.security;

import com.solaris.backend.entity.UserRole;
import com.solaris.backend.exception.AuthenticationDataUnavailableException;
import com.solaris.backend.exception.UnauthorizedException;
import com.solaris.backend.service.AccessTokenAuthenticationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {
    private final AccessTokenAuthenticationService authenticationService = mock(AccessTokenAuthenticationService.class);
    private final JwtAuthenticationFilter filter =
            new JwtAuthenticationFilter(authenticationService, new SecurityErrorWriter(new ObjectMapper()));

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void missingHeaderContinuesWithoutAuthentication() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var continued = new AtomicBoolean();

        filter.doFilter(request, response, (ignoredRequest, ignoredResponse) -> continued.set(true));

        assertThat(continued).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(authenticationService);
    }

    @Test
    void malformedHeaderReturnsJsonUnauthorized() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/homeowner/profile");
        request.addHeader("Authorization", "Token abc");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (ignoredRequest, ignoredResponse) -> { });

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(response.getContentAsString()).contains("Malformed Authorization header");
        verifyNoInteractions(authenticationService);
    }

    @Test
    void rejectedAccessTokenReturnsUnauthorizedAndStopsTheChain() throws Exception {
        when(authenticationService.authenticate("rejected"))
                .thenThrow(new UnauthorizedException("Access token is invalid or expired"));
        var response = new MockHttpServletResponse();
        var continued = new AtomicBoolean();

        filter.doFilter(bearerRequest("rejected"), response, (request, ignoredResponse) -> continued.set(true));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("Access token is invalid or expired");
        assertThat(continued).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void unavailableAuthenticationReturnsServiceUnavailable() throws Exception {
        when(authenticationService.authenticate("valid"))
                .thenThrow(new AuthenticationDataUnavailableException(new IllegalStateException("internal detail")));
        var response = new MockHttpServletResponse();

        filter.doFilter(bearerRequest("valid"), response, (request, ignoredResponse) -> {
            throw new AssertionError("The filter chain should stop");
        });

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString()).contains("Authentication data is temporarily unavailable")
                .doesNotContain("internal detail");
    }

    @Test
    void acceptedPrincipalAuthenticatesTheRequestWithItsRole() throws Exception {
        var owner = new AuthenticatedUser(3L, "owner@example.com", UserRole.HOMEOWNER);
        when(authenticationService.authenticate("valid")).thenReturn(owner);
        var response = new MockHttpServletResponse();
        var continued = new AtomicBoolean();

        filter.doFilter(bearerRequest("valid"), response, (request, ignoredResponse) -> continued.set(true));

        assertThat(continued).isTrue();
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(owner);
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_HOMEOWNER");
    }

    private MockHttpServletRequest bearerRequest(String token) {
        var request = new MockHttpServletRequest("GET", "/api/homeowner/profile");
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
