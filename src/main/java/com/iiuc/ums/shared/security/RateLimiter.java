package com.iiuc.ums.shared.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory sliding-window limiter (per key, e.g. "otp-ip:1.2.3.4").
 * Good for one server; use a shared store (Redis) if the app ever runs on several servers.
 */
@Component
public class RateLimiter {

    private static final int MAX_KEYS = 50_000;

    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Records one hit and returns false when the key already has {@code max} hits inside {@code window}. */
    public boolean tryAcquire(String key, int max, Duration window) {
        if (hits.size() > MAX_KEYS) {
            hits.clear(); // crude protection against memory exhaustion
        }
        Instant now = clock.instant();
        Deque<Instant> deque = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst().isBefore(now.minus(window))) {
                deque.pollFirst();
            }
            if (deque.size() >= max) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
