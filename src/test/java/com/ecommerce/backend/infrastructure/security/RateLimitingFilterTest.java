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

        assertThat(status(filter, "203.0.113.7", "10.0.0.1")).isEqualTo(200);
        assertThat(status(filter, "203.0.113.7", "10.0.0.2")).isEqualTo(200);
        assertThat(status(filter, "203.0.113.7", "10.0.0.3")).isEqualTo(429);
        assertThat(status(filter, "203.0.113.8", "10.0.0.3")).isEqualTo(200);
    }

    private static int status(RateLimitingFilter filter, String remoteAddr, String forwardedFor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/product");
        request.setRemoteAddr(remoteAddr);
        request.addHeader("X-Forwarded-For", forwardedFor);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
