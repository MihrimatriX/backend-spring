package com.ecommerce.backend.infrastructure.security;

import com.ecommerce.backend.application.service.MetricsService;
import com.ecommerce.backend.infrastructure.config.RateLimitProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RateLimitingFilterTest {

    @Test
    void changingForwardedForHeaderDoesNotResetTheLimit() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setPermitPerMinute(2);
        RateLimitingFilter filter = new RateLimitingFilter(properties, mock(MetricsService.class), new ObjectMapper());

        assertThat(get(filter, "203.0.113.7", "10.0.0.1")).isEqualTo(200);
        assertThat(get(filter, "203.0.113.7", "10.0.0.2")).isEqualTo(200);
        assertThat(get(filter, "203.0.113.7", "10.0.0.3")).isEqualTo(429);
        assertThat(get(filter, "203.0.113.8", "10.0.0.3")).isEqualTo(200);
    }

    @Test
    void authEndpointsShareTheirOwnStricterLimit() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setPermitPerMinute(0);
        properties.setAuthPermitPerMinute(2);
        RateLimitingFilter filter = new RateLimitingFilter(properties, mock(MetricsService.class), new ObjectMapper());

        assertThat(status(filter, "POST", "/api/auth/login")).isEqualTo(200);
        assertThat(status(filter, "POST", "/api/auth/forgot-password")).isEqualTo(200);
        assertThat(status(filter, "POST", "/api/auth/forgot-password")).isEqualTo(429);
        assertThat(status(filter, "POST", "/api/%61uth/login")).isEqualTo(429);
        assertThat(status(filter, "POST", "/api/auth/logout")).isEqualTo(200);
        assertThat(status(filter, "GET", "/api/product")).isEqualTo(200);
    }

    private static int get(RateLimitingFilter filter, String remoteAddr, String forwardedFor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/product");
        request.setRemoteAddr(remoteAddr);
        request.addHeader("X-Forwarded-For", forwardedFor);
        return status(filter, request);
    }

    private static int status(RateLimitingFilter filter, String method, String path) throws Exception {
        return status(filter, new MockHttpServletRequest(method, path));
    }

    private static int status(RateLimitingFilter filter, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
