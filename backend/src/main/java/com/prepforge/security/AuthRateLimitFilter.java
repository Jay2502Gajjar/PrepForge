package com.prepforge.security;

import com.prepforge.dto.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight, bounded in-memory sliding-window rate limiter for auth endpoints.
 * Registered exclusively inside {@code SecurityConfig}'s filter chain (no {@code @Component}).
 *
 * <p>Note: For multi-replica production deployments, replace this in-memory store with a
 * distributed rate limiter such as Redis + Bucket4j.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh"
    );
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMs;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(boolean enabled, int maxRequests, long windowSeconds, ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMs = Math.max(1, windowSeconds) * 1000L;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!enabled
                || !HttpMethod.POST.matches(request.getMethod())
                || !PROTECTED_PATHS.contains(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request) + "|" + request.getRequestURI();
        long now = System.currentTimeMillis();
        long retryAfterSeconds = tryConsume(clientKey, now);

        if (retryAfterSeconds > 0) {
            ApiErrorResponse errorBody = new ApiErrorResponse(
                    Instant.now(),
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                    "Too many requests. Please try again later.",
                    Map.of()
            );
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), errorBody);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long tryConsume(String key, long now) {
        if (buckets.size() >= MAX_TRACKED_KEYS) {
            pruneExpired(now);
            if (buckets.size() >= MAX_TRACKED_KEYS && !buckets.containsKey(key)) {
                Iterator<String> it = buckets.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        long cutoff = now - windowMs;
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                long oldest = timestamps.peekFirst();
                long waitMs = Math.max(1000L, (oldest + windowMs) - now);
                return (waitMs + 999L) / 1000L;
            }
            timestamps.addLast(now);
            return 0L;
        }
    }

    private void pruneExpired(long now) {
        long cutoff = now - windowMs;
        buckets.entrySet().removeIf(entry -> {
            Deque<Long> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null ? remoteAddr : "unknown";
    }
}
