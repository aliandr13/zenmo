package com.github.aliandr13.zenmo.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void validAccessTokenPutsUserIdIntoMdcDuringRequestAndRemovesItAfter() throws Exception {
        UUID userId = UUID.randomUUID();
        givenToken("good", userId.toString(), "user@example.com", "access");
        AtomicReference<String> seenInChain = new AtomicReference<>();

        filter.doFilter(request("good"), new MockHttpServletResponse(),
                (req, res) -> seenInChain.set(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)));

        assertThat(seenInChain.get()).isEqualTo(userId.toString());
        assertThat(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)).isNull();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(((UserPrincipal) auth.getPrincipal()).userId()).isEqualTo(userId);
        assertThat(auth.getDetails()).isNotNull();
    }

    @Test
    void errorDispatchAlsoPutsUserIdIntoMdc() throws Exception {
        UUID userId = UUID.randomUUID();
        givenToken("good", userId.toString(), "user@example.com", "access");
        MockHttpServletRequest errorDispatch = request("good");
        errorDispatch.setDispatcherType(DispatcherType.ERROR);
        AtomicReference<String> seenInChain = new AtomicReference<>();

        filter.doFilter(errorDispatch, new MockHttpServletResponse(),
                (req, res) -> seenInChain.set(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)));

        assertThat(seenInChain.get()).isEqualTo(userId.toString());
        assertThat(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)).isNull();
    }

    @Test
    void tokenWithoutEmailDoesNotAuthenticate() throws Exception {
        givenToken("no-email", UUID.randomUUID().toString(), null, "access");
        AtomicReference<String> seenInChain = new AtomicReference<>("unset");

        filter.doFilter(request("no-email"), new MockHttpServletResponse(),
                (req, res) -> seenInChain.set(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)));

        assertThat(seenInChain.get()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void tokenWithoutSubjectDoesNotAuthenticate() throws Exception {
        givenToken("no-sub", null, "user@example.com", "access");

        filter.doFilter(request("no-sub"), new MockHttpServletResponse(), (req, res) -> { });

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void requestWithoutBearerTokenIsNotParsed() throws Exception {
        MockHttpServletRequest noHeader = new MockHttpServletRequest("GET", "/api/accounts");
        MockHttpServletRequest basic = new MockHttpServletRequest("GET", "/api/accounts");
        basic.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        filter.doFilter(noHeader, new MockHttpServletResponse(), (req, res) -> { });
        filter.doFilter(basic, new MockHttpServletResponse(), (req, res) -> { });

        verifyNoInteractions(jwtService);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void mdcIsClearedEvenWhenTheRequestFails() {
        givenToken("good", UUID.randomUUID().toString(), "user@example.com", "access");
        FilterChain failing = (req, res) -> {
            throw new ServletException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(request("good"), new MockHttpServletResponse(), failing))
                .isInstanceOf(ServletException.class);

        assertThat(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)).isNull();
    }

    @Test
    void refreshTokenDoesNotSetMdc() throws Exception {
        givenToken("refresh", UUID.randomUUID().toString(), "user@example.com", "refresh");
        AtomicReference<String> seenInChain = new AtomicReference<>("unset");

        filter.doFilter(request("refresh"), new MockHttpServletResponse(),
                (req, res) -> seenInChain.set(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)));

        assertThat(seenInChain.get()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void invalidTokenDoesNotSetMdc() throws Exception {
        given(jwtService.parseAndValidate("bad")).willThrow(new JwtException("invalid"));
        AtomicReference<String> seenInChain = new AtomicReference<>("unset");

        filter.doFilter(request("bad"), new MockHttpServletResponse(),
                (req, res) -> seenInChain.set(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)));

        assertThat(seenInChain.get()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @SuppressWarnings("unchecked")
    private void givenToken(String token, String subject, String email, String typ) {
        Claims claims = mock(Claims.class);
        given(claims.getSubject()).willReturn(subject);
        given(claims.get("email", String.class)).willReturn(email);
        given(claims.get("typ", String.class)).willReturn(typ);
        Jws<Claims> jws = mock(Jws.class);
        given(jws.getPayload()).willReturn(claims);
        given(jwtService.parseAndValidate(token)).willReturn(jws);
    }

    private static MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/accounts");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return request;
    }
}
