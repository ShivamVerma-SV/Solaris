package com.solaris.backend.service;

import com.solaris.backend.exception.AuthenticationDataUnavailableException;
import com.solaris.backend.exception.UnauthorizedException;
import com.solaris.backend.repository.UserRepository;
import com.solaris.backend.security.AuthenticatedUser;
import com.solaris.backend.security.JwtService;
import com.solaris.backend.security.TokenType;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccessTokenAuthenticationService {
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public AuthenticatedUser authenticate(String token) {
        AccessTokenClaims tokenClaims = parse(token);
        String email = tokenClaims.email();
        String role = tokenClaims.role();

        try {
            // Check the current account so disabling it or changing its role takes effect immediately.
            return userRepository.findById(tokenClaims.userId())
                    .filter(user -> user.isEnabled() && user.getEmail().equalsIgnoreCase(email)
                            && user.getRole().name().equals(role))
                    .map(user -> new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole()))
                    .orElseThrow(() -> new UnauthorizedException("Access token is no longer valid"));
        } catch (DataAccessException exception) {
            throw new AuthenticationDataUnavailableException(exception);
        }
    }

    private AccessTokenClaims parse(String token) {
        try {
            Claims claims = jwtService.extractClaims(token);
            if (!TokenType.ACCESS.name().equals(claims.get("type", String.class))) {
                throw new UnauthorizedException("Only access tokens may authenticate API requests");
            }

            String email = claims.getSubject();
            String role = claims.get("role", String.class);
            Number userId = claims.get("userId", Number.class);
            if (email == null || role == null || userId == null) {
                throw new UnauthorizedException("Access token is invalid");
            }
            return new AccessTokenClaims(userId.longValue(), email, role);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new UnauthorizedException("Access token is invalid or expired");
        }
    }

    private record AccessTokenClaims(long userId, String email, String role) {
    }
}
