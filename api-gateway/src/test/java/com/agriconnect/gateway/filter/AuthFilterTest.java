package com.agriconnect.gateway.filter;

import com.agriconnect.gateway.security.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthFilterTest {
    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final AuthFilter filter = new AuthFilter(jwtUtil);

    @Test
    void rejectsNonAdminOnMarketplaceAdminRoute() {
        when(jwtUtil.isTokenValid("user-token")).thenReturn(true);
        when(jwtUtil.extractClaims("user-token")).thenReturn(claims("BUYER"));
        var exchange = exchange("/api/marketplace/admin/all-orders");
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        filter.apply(new AuthFilter.Config()).filter(exchange, chain).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }

    @Test
    void allowsAdminAndForwardsTrustedRoleHeader() {
        when(jwtUtil.isTokenValid("admin-token")).thenReturn(true);
        when(jwtUtil.extractClaims("admin-token")).thenReturn(claims("ADMIN"));
        var exchange = exchange("/api/admin/users");
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter.apply(new AuthFilter.Config()).filter(exchange, chain).block();

        var captor = org.mockito.ArgumentCaptor.forClass(
                org.springframework.web.server.ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        assertEquals("ADMIN", captor.getValue().getRequest().getHeaders().getFirst("X-User-Role"));
    }

    private MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("Authorization", "Bearer " + (path.startsWith("/api/admin") ? "admin-token" : "user-token"))
                .build());
    }

    private Claims claims(String role) {
        return Jwts.claims().subject("person@example.test")
                .add("userId", UUID.randomUUID().toString())
                .add("role", role).build();
    }
}
