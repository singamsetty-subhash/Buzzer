package com.buzzerx.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight sliding-window rate limiter protecting auth endpoints, buzzer presses, and general API traffic.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final int pressPerSecond;
    private final int authPerMinute;
    private final int defaultPerMinute;

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitFilter(
            @Value("${app.rate-limit.press-per-second:5}") int pressPerSecond,
            @Value("${app.rate-limit.auth-per-minute:30}") int authPerMinute,
            @Value("${app.rate-limit.default-per-minute:240}") int defaultPerMinute) {
        this.pressPerSecond = pressPerSecond;
        this.authPerMinute = authPerMinute;
        this.defaultPerMinute = defaultPerMinute;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith("/ws") || uri.startsWith("/actuator") || uri.startsWith("/swagger") || uri.startsWith("/v3/api-docs")) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request);
        String bucket;
        long windowMs;
        int limit;

        if (uri.equals("/api/buzzer/press")) {
            // Prefer authenticated Authorization header hash so NATed exam halls don't block each other
            String auth = request.getHeader("Authorization");
            clientKey = auth != null ? "auth:" + auth.hashCode() : clientKey;
            bucket = "press:" + clientKey;
            windowMs = 1_000L;
            limit = pressPerSecond;
        } else if (uri.startsWith("/api/auth/login") || uri.startsWith("/api/auth/register")) {
            bucket = "auth:" + clientKey;
            windowMs = 60_000L;
            limit = authPerMinute;
        } else {
            bucket = "api:" + clientKey;
            windowMs = 60_000L;
            limit = defaultPerMinute;
        }

        if (!tryAcquire(bucket, windowMs, limit)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"Too many requests. Please slow down.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean tryAcquire(String key, long windowMs, int limit) {
        long now = System.currentTimeMillis();
        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStart >= windowMs) {
                return new WindowCounter(now, new AtomicInteger(0));
            }
            return existing;
        });
        // Periodic lightweight cleanup to keep memory bounded
        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(e -> now - e.getValue().windowStart > 120_000L);
        }
        return counter.count.incrementAndGet() <= limit;
    }

    public static String resolveClientIp(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private record WindowCounter(long windowStart, AtomicInteger count) {}
}
