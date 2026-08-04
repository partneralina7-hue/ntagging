package com.ntagging.security;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 保存当前进程内有界的登录失败窗口。
 *
 * <p>同时限制“用户名 + 客户端地址”和客户端地址总失败数。固定条带锁保证同一地址的检查、
 * BCrypt 验证与记录串行，信号量则在不同条带并发创建 key 时原子限制总容量。</p>
 */
@Service
public class LoginAttemptService {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_USER_FAILURES = 5;
    private static final int MAX_ADDRESS_FAILURES = 30;
    private static final int MAX_KEYS = 4096;
    private static final int LOCK_STRIPES = 256;
    private static final String INVALID_USERNAME_KEY = "<invalid-username>";

    private final Map<AttemptKey, AttemptWindow> attempts = new ConcurrentHashMap<>();
    private final ReentrantLock[] keyLocks = new ReentrantLock[LOCK_STRIPES];
    private final Semaphore availableKeySlots = new Semaphore(MAX_KEYS);
    private final Clock clock;

    public LoginAttemptService(Clock clock) {
        this.clock = clock;
        for (int index = 0; index < keyLocks.length; index++) {
            keyLocks[index] = new ReentrantLock();
        }
    }

    /** 同一客户端地址的认证请求共用临界区，使地址级阈值在并发下仍精确生效。 */
    public <T> T withKeyLock(String username, String remoteAddress, Supplier<T> operation) {
        ReentrantLock lock = lock(remoteAddress);
        lock.lock();
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }

    public boolean isBlocked(String username, String remoteAddress) {
        Instant now = clock.instant();
        removeExpired(now);
        AttemptKey userKey = userKey(username, remoteAddress);
        AttemptKey addressKey = addressKey(remoteAddress);
        AttemptWindow userWindow = attempts.get(userKey);
        AttemptWindow addressWindow = attempts.get(addressKey);
        if (userWindow != null && userWindow.failureCount() >= MAX_USER_FAILURES) {
            return true;
        }
        if (addressWindow != null && addressWindow.failureCount() >= MAX_ADDRESS_FAILURES) {
            return true;
        }

        // 在进入昂贵 BCrypt 前预留所需状态；容量满时直接限流，避免无法记录的失败反复消耗 CPU。
        int missingKeys = (userWindow == null ? 1 : 0) + (addressWindow == null ? 1 : 0);
        if (missingKeys > 0 && !availableKeySlots.tryAcquire(missingKeys)) {
            return true;
        }
        if (userWindow == null) {
            attempts.put(userKey, new AttemptWindow(now, 0));
        }
        if (addressWindow == null) {
            attempts.put(addressKey, new AttemptWindow(now, 0));
        }
        return false;
    }

    public void recordFailure(String username, String remoteAddress) {
        Instant now = clock.instant();
        removeExpired(now);
        AttemptKey userKey = userKey(username, remoteAddress);
        AttemptKey addressKey = addressKey(remoteAddress);
        if (!reserveMissing(userKey, addressKey, now)) {
            return;
        }
        attempts.computeIfPresent(userKey, (ignored, current) -> current.increment(now));
        attempts.computeIfPresent(addressKey, (ignored, current) -> current.increment(now));
    }

    public void clear(String username, String remoteAddress) {
        removeExpired(clock.instant());
        remove(userKey(username, remoteAddress));
        remove(addressKey(remoteAddress));
    }

    int trackedKeyCount() {
        return attempts.size();
    }

    private boolean reserveMissing(AttemptKey userKey, AttemptKey addressKey, Instant now) {
        boolean missingUser = !attempts.containsKey(userKey);
        boolean missingAddress = !attempts.containsKey(addressKey);
        int missing = (missingUser ? 1 : 0) + (missingAddress ? 1 : 0);
        if (missing > 0 && !availableKeySlots.tryAcquire(missing)) {
            return false;
        }
        if (missingUser) {
            attempts.put(userKey, new AttemptWindow(now, 0));
        }
        if (missingAddress) {
            attempts.put(addressKey, new AttemptWindow(now, 0));
        }
        return true;
    }

    private void removeExpired(Instant now) {
        for (Map.Entry<AttemptKey, AttemptWindow> entry : attempts.entrySet()) {
            if (!entry.getValue().isExpired(now)) {
                continue;
            }
            ReentrantLock entryLock = lock(entry.getKey().remoteAddress());
            if (!entryLock.tryLock()) {
                continue;
            }
            try {
                if (attempts.remove(entry.getKey(), entry.getValue())) {
                    availableKeySlots.release();
                }
            } finally {
                entryLock.unlock();
            }
        }
    }

    private void remove(AttemptKey key) {
        if (attempts.remove(key) != null) {
            availableKeySlots.release();
        }
    }

    private ReentrantLock lock(String remoteAddress) {
        String address = normalizeAddress(remoteAddress);
        return keyLocks[Math.floorMod(address.hashCode(), keyLocks.length)];
    }

    private AttemptKey userKey(String username, String remoteAddress) {
        String normalized = AdminCredentialPolicy.normalizeUsername(username);
        if (!AdminCredentialPolicy.isValidUsername(normalized)) {
            normalized = INVALID_USERNAME_KEY;
        }
        return new AttemptKey(AttemptScope.USER_ADDRESS, normalized, normalizeAddress(remoteAddress));
    }

    private AttemptKey addressKey(String remoteAddress) {
        return new AttemptKey(AttemptScope.ADDRESS, "", normalizeAddress(remoteAddress));
    }

    private String normalizeAddress(String remoteAddress) {
        return remoteAddress == null ? "" : remoteAddress.trim().toLowerCase(Locale.ROOT);
    }

    private enum AttemptScope {
        USER_ADDRESS,
        ADDRESS
    }

    private record AttemptKey(AttemptScope scope, String username, String remoteAddress) {
    }

    private record AttemptWindow(Instant startedAt, int failureCount) {

        private AttemptWindow increment(Instant now) {
            return isExpired(now) ? new AttemptWindow(now, 1)
                    : new AttemptWindow(startedAt, failureCount + 1);
        }

        private boolean isExpired(Instant now) {
            return !now.isBefore(startedAt.plus(WINDOW));
        }
    }
}
