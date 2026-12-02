package com.github.aliandr13.zenmo.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filter that authenticates requests using a Bearer JWT. For an authenticated request the user id is put into the
 * logging MDC under {@link #MDC_USER_ID} for the rest of the request, so every log line shows who made the call.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** MDC key holding the authenticated user's id (see {@code logback-spring.xml}). */
    public static final String MDC_USER_ID = "userId";

    private final JwtService jwtService;

    /**
     * Constructor.
     */
    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            try {
                Jws<Claims> jws = jwtService.parseAndValidate(token);
                Claims claims = jws.getPayload();
                String subject = claims.getSubject();
                String email = claims.get("email", String.class);
                String typ = claims.get("typ", String.class);

                // Do not require an empty SecurityContext: AnonymousAuthenticationFilter may run
                // before this filter, leaving a non-null anonymous Authentication in the holder.
                if ("access".equals(typ) && subject != null && email != null) {
                    UUID userId = UUID.fromString(subject);
                    UserPrincipal principal = new UserPrincipal(userId, email, "<jwt>");
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    MDC.put(MDC_USER_ID, userId.toString());
                }
            } catch (Exception ignored) {
                // Invalid token – leave context unauthenticated
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Jetty reuses threads: never leak one request's user into the next.
            MDC.remove(MDC_USER_ID);
        }
    }

    /**
     * Also runs on the error dispatch ({@code /error}), so lines logged while the error is handled still carry the
     * user id. The default ({@code true}) skips it, and those lines would show {@code [user=-]}.
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }
}

