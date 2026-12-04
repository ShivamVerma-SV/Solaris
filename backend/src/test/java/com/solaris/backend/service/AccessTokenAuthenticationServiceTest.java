package com.solaris.backend.service;

import com.solaris.backend.entity.User;
import com.solaris.backend.entity.UserRole;
import com.solaris.backend.exception.AuthenticationDataUnavailableException;
import com.solaris.backend.exception.UnauthorizedException;
import com.solaris.backend.repository.UserRepository;
import com.solaris.backend.security.AuthenticatedUser;
import com.solaris.backend.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccessTokenAuthenticationServiceTest {
    private static final String TEST_SECRET = "test-only-secret-key-that-is-at-least-thirty-two-bytes-long";

    private final UserRepository users = mock(UserRepository.class);
    private final JwtService tokens = new JwtService(TEST_SECRET, Duration.ofMinutes(15), Duration.ofDays(7));
    private final AccessTokenAuthenticationService service = new AccessTokenAuthenticationService(tokens, users);
    private final User owner = User.builder()
            .id(3L).email("owner@example.com").role(UserRole.HOMEOWNER).enabled(true).build();

    @Test
    void authenticatesAnUnchangedAccount() {
        when(users.findById(3L)).thenReturn(Optional.of(owner));

        assertThat(service.authenticate(tokens.generateAccessToken(owner)))
                .isEqualTo(new AuthenticatedUser(3L, "owner@example.com", UserRole.HOMEOWNER));
    }

    @Test
    void rejectsDisabledAccountEvenWhenTheTokenIsStillValid() {
        String token = tokens.generateAccessToken(owner);
        owner.setEnabled(false);
        when(users.findById(3L)).thenReturn(Optional.of(owner));

        assertThatExceptionOfType(UnauthorizedException.class)
                .isThrownBy(() -> service.authenticate(token))
                .withMessage("Access token is no longer valid");
    }

    @Test
    void rejectsStaleRoleEvenWhenTheTokenIsStillValid() {
        String token = tokens.generateAccessToken(owner);
        owner.setRole(UserRole.ADMIN);
        when(users.findById(3L)).thenReturn(Optional.of(owner));

        assertThatExceptionOfType(UnauthorizedException.class)
                .isThrownBy(() -> service.authenticate(token))
                .withMessage("Access token is no longer valid");
    }

    @Test
    void rejectsRefreshTokensBeforeLookingUpAnAccount() {
        assertThatExceptionOfType(UnauthorizedException.class)
                .isThrownBy(() -> service.authenticate(tokens.generateRefreshToken(owner)))
                .withMessage("Only access tokens may authenticate API requests");
        verifyNoInteractions(users);
    }

    @Test
    void rejectsInvalidAndExpiredTokensBeforeLookingUpAnAccount() {
        var expiredTokens = new JwtService(TEST_SECRET, Duration.ofSeconds(-1), Duration.ofDays(7));
        for (String token : new String[] {"not-a-jwt", expiredTokens.generateAccessToken(owner)}) {
            assertThatExceptionOfType(UnauthorizedException.class)
                    .isThrownBy(() -> service.authenticate(token))
                    .withMessage("Access token is invalid or expired");
        }
        verifyNoInteractions(users);
    }

    @Test
    void translatesDatabaseFailureToAnApplicationError() {
        var failure = new DataAccessResourceFailureException("Connection unavailable");
        when(users.findById(3L)).thenThrow(failure);

        assertThatExceptionOfType(AuthenticationDataUnavailableException.class)
                .isThrownBy(() -> service.authenticate(tokens.generateAccessToken(owner)))
                .withCause(failure);
    }
}
