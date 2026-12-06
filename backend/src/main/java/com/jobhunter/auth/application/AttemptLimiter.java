package com.jobhunter.auth.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

@Component
public class AttemptLimiter {
    public static class TooManyAttemptsException extends RuntimeException {
        public TooManyAttemptsException() {
            super("Muitas tentativas. Aguarde alguns minutos e tente de novo.");
        }
    }

    private final AuthProperties properties;
    private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public AttemptLimiter(AuthProperties properties) {
        this.properties = properties;
    }

    public void check(String key) {
        if (count(key) >= properties.maxAttempts()) {
            throw new TooManyAttemptsException();
        }
    }

    public void record(String key) {
        Deque<Instant> deque = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(Instant.now());
        }
    }

    public void reset(String key) {
        attempts.remove(key);
    }

    private int count(String key) {
        Deque<Instant> deque = attempts.get(key);
        if (deque == null) return 0;
        Instant limit = Instant.now().minus(Duration.ofMinutes(properties.attemptWindowMinutes()));
        synchronized (deque) {
            while (!deque.isEmpty() && deque.peekFirst().isBefore(limit)) {
                deque.pollFirst();
            }
            return deque.size();
        }
    }
}
