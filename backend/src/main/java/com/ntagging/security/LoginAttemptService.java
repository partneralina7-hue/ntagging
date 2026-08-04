package com.ntagging.security;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * 保存当前进程内的登录失败窗口。
 *
 * <p>键只采用规范化用户名和容器提供的远端地址，不读取可伪造的转发请求头。</p>
 */
@Service
public class LoginAttemptService {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(1);
    private static final int MAX_FAILURES = 5;
    private static final int LOCK_STRIPES = 256;

    private final ConcurrentHashMap<AttemptKey, AttemptWindow> attempts = new ConcurrentHashMap<>();
    private final Object[] keyLocks = new Object[LOCK_STRIPES];
    private final AtomicReference<Instant> nextCleanupAt = new AtomicReference<>(Instant.MIN);
    private final Clock clock;

    public LoginAttemptService(Clock clock) {
        this.clock = clock;
        for (int index = 0; index < keyLocks.length; index++) {
            keyLocks[index] = new Object();
        }
    }

    /**
     * 同一限流 key 的“检查、认证、记录结果”必须处于同一临界区。
     * 固定数量的条带锁避免攻击者通过随机用户名制造无界锁对象。
     */
    public <T> T withKeyLock(String username, String remoteAddress, Supplier<T> operation) {
        AttemptKey key = key(username, remoteAddress);
        Object lock = keyLocks[Math.floorMod(key.hashCode(), keyLocks.length)];
        synchronized (lock) {
            return operation.get();
        }
    }

    public boolean isBlocked(String username, String remoteAddress) {
        AttemptKey key = key(username, remoteAddress);
        Instant now = clock.instant();
        cleanupExpiredEntries(now);
        AttemptWindow current = attempts.computeIfPresent(key,
                (ignored, window) -> window.isExpired(now) ? null : window);
        return current != null && current.failureCount() >= MAX_FAILURES;
    }

    public void recordFailure(String username, String remoteAddress) {
        AttemptKey key = key(username, remoteAddress);
        Instant now = clock.instant();
        cleanupExpiredEntries(now);
        attempts.compute(key, (ignored, current) -> {
            if (current == null || current.isExpired(now)) {
                return new AttemptWindow(now, 1);
            }
            return new AttemptWindow(current.startedAt(), current.failureCount() + 1);
        });
    }

    public void clear(String username, String remoteAddress) {
        cleanupExpiredEntries(clock.instant());
        attempts.remove(key(username, remoteAddress));
    }

    private void cleanupExpiredEntries(Instant now) {
        Instant scheduled = nextCleanupAt.get();
        if (now.isBefore(scheduled)
                || !nextCleanupAt.compareAndSet(scheduled, now.plus(CLEANUP_INTERVAL))) {
            return;
        }
        // ConcurrentHashMap 允许遍历期间并发删除；窗口判断与限流使用同一个注入时钟。
        attempts.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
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
