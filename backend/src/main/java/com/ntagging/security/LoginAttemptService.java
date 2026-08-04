package com.ntagging.security;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 保存当前进程内的登录失败窗口。
 *
 * <p>键只采用规范化用户名和容器提供的远端地址，不读取可伪造的转发请求头。</p>
 */
@Service
public class LoginAttemptService {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_FAILURES = 5;

    private final ConcurrentHashMap<AttemptKey, AttemptWindow> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String username, String remoteAddress) {
        AttemptKey key = key(username, remoteAddress);
        Instant now = clock.instant();
        AttemptWindow current = attempts.computeIfPresent(key,
                (ignored, window) -> window.isExpired(now) ? null : window);
        return current != null && current.failureCount() >= MAX_FAILURES;
    }

    public void recordFailure(String username, String remoteAddress) {
        AttemptKey key = key(username, remoteAddress);
        Instant now = clock.instant();
        attempts.compute(key, (ignored, current) -> {
            if (current == null || current.isExpired(now)) {
                return new AttemptWindow(now, 1);
            }
            return new AttemptWindow(current.startedAt(), current.failureCount() + 1);
        });
    }

    public void clear(String username, String remoteAddress) {
        attempts.remove(key(username, remoteAddress));
    }

    private AttemptKey key(String username, String remoteAddress) {
        String normalizedUsername = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return new AttemptKey(normalizedUsername, remoteAddress == null ? "" : remoteAddress);
    }

    private record AttemptKey(String username, String remoteAddress) {
    }

    private record AttemptWindow(Instant startedAt, int failureCount) {

        private boolean isExpired(Instant now) {
            return !now.isBefore(startedAt.plus(WINDOW));
        }
    }
}
