package com.ecommerce.backend.infrastructure.security;

import com.ecommerce.backend.application.dto.BaseResponseDto;
import com.ecommerce.backend.application.service.MetricsService;
import com.ecommerce.backend.infrastructure.config.RateLimitProperties;
import com.ecommerce.backend.infrastructure.logging.ErrorResponseSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IP başına sabit pencereli (1 dakika) istek limiti — docs/API_CONTRACT.md §1.4. Kimlik uçlarının ayrıca kendi,
 * daha sıkı limiti vardır; şifre denemesini ve başkasının adresine toplu e-posta gönderilmesini sınırlar.
 * {@code X-Forwarded-For} doğrudan okunmaz (istemci uydurabilir); ters vekil arkasında
 * {@code server.forward-headers-strategy=native} ile adresi Tomcat çözer.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000;

    private final RateLimitProperties properties;
    private final MetricsService metricsService;
    private final ObjectMapper objectMapper;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private static final class Window {
        long start;
        int count;
    }

    private record Usage(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/health")
                || path.startsWith("/actuator")
                || path.startsWith("/api/health")
                || path.startsWith("/api/metrics")
                || path.startsWith("/swagger")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        String ip = request.getRemoteAddr();
        long now = System.currentTimeMillis();
        Usage usage = null;
        if (properties.getPermitPerMinute() > 0) {
            usage = count(ip, properties.getPermitPerMinute(), now);
        }
        if ((usage == null || usage.allowed()) && properties.getAuthPermitPerMinute() > 0 && isAuthAttempt(request)) {
            usage = count("auth:" + ip, properties.getAuthPermitPerMinute(), now);
        }
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().start >= WINDOW_MILLIS);
        }

        if (usage != null) {
            response.setHeader("X-Rate-Limit-Remaining", String.valueOf(usage.remaining()));
        }
        if (usage == null || usage.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        metricsService.incrementRateLimitExceededCounter(ip);
        log.warn("Rate limit aşıldı: ip={} path={}", ip, request.getRequestURI());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(usage.retryAfterSeconds()));
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        BaseResponseDto<Void> body = BaseResponseDto.fail("RATE_LIMITED",
                "Çok fazla istek. Lütfen biraz sonra tekrar deneyin.");
        ErrorResponseSupport.attachTraceId(body);
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private Usage count(String key, int limit, long now) {
        Window w = windows.computeIfAbsent(key, k -> new Window());
        synchronized (w) {
            if (now - w.start >= WINDOW_MILLIS) {
                w.start = now;
                w.count = 0;
            }
            w.count++;
            return new Usage(w.count <= limit, Math.max(0, limit - w.count),
                    Math.max(1, (w.start + WINDOW_MILLIS - now + 999) / 1000));
        }
    }

    private static boolean isAuthAttempt(HttpServletRequest request) {
        // Çözülmüş yol: "/api/%61uth/login" da aynı uca gider ve limiti atlamamalı
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return "POST".equals(request.getMethod()) && path.startsWith("/api/auth/") && !path.equals("/api/auth/logout");
    }
}
