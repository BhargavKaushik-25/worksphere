package com.nexoralabs.worksphere.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class BearerJwtAuthenticationFilter extends OncePerRequestFilter {

    private final SecretKey signingKey;

    public BearerJwtAuthenticationFilter(String secret) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("AUTH_JWT_SECRET must be configured with at least 32 characters");
        }
        signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = Jwts.parser().verifyWith(signingKey).build()
                        .parseSignedClaims(header.substring(7)).getPayload();
                UUID userId = UUID.fromString(claims.getSubject());
                if (claims.getExpiration() == null) {
                    throw new IllegalArgumentException("JWT expiration is required");
                }
                List<SimpleGrantedAuthority> authorities = authoritiesFrom(claims);
                var authentication = new UsernamePasswordAuthenticationToken(userId, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (RuntimeException ignored) {
                // Leave invalid credentials unauthenticated for the security chain to handle.
            }
        }
        chain.doFilter(request, response);
    }

    private List<SimpleGrantedAuthority> authoritiesFrom(Claims claims) {
        Object rolesClaim = claims.get("roles");
        if (!(rolesClaim instanceof List<?> roles)) {
            throw new IllegalArgumentException("JWT roles must be a list of strings");
        }
        List<SimpleGrantedAuthority> authorities = new ArrayList<>(roles.size());
        for (Object role : roles) {
            if (!(role instanceof String roleName)) {
                throw new IllegalArgumentException("JWT roles must be a list of strings");
            }
            authorities.add(new SimpleGrantedAuthority("ROLE_" + roleName));
        }
        return authorities;
    }
}