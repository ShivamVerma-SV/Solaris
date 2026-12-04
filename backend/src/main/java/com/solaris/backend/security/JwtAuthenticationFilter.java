package com.solaris.backend.security;

import com.solaris.backend.exception.AuthenticationDataUnavailableException;
import com.solaris.backend.exception.UnauthorizedException;
import com.solaris.backend.service.AccessTokenAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final AccessTokenAuthenticationService authenticationService;
    private final SecurityErrorWriter securityErrorWriter;

    public JwtAuthenticationFilter(AccessTokenAuthenticationService authenticationService,
                                   SecurityErrorWriter securityErrorWriter) {
        this.authenticationService = authenticationService;
        this.securityErrorWriter = securityErrorWriter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");

        if (header == null) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!header.startsWith("Bearer ") || header.length() == 7) {
            securityErrorWriter.writeUnauthorized(request, response, "Malformed Authorization header");
            return;
        }

        String token = header.substring(7).trim();

        try {
            AuthenticatedUser user = authenticationService.authenticate(token);
            var authority = new SimpleGrantedAuthority("ROLE_" + user.role().name());
            var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (UnauthorizedException exception) {
            SecurityContextHolder.clearContext();
            securityErrorWriter.writeUnauthorized(request, response, exception.getMessage());
            return;
        } catch (AuthenticationDataUnavailableException exception) {
            SecurityContextHolder.clearContext();
            securityErrorWriter.writeServiceUnavailable(request, response, exception.getMessage());
            return;
        }

        filterChain.doFilter(request, response);
    }
}
