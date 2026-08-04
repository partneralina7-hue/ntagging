package com.ntagging.inquiry;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 单进程询盘限流器：固定 64 把分段锁，有界 key 状态，并在跨 key 请求时回收过期项。
 */
@Component
public class InquiryRateLimiter {

    private static final int MAX_SUCCESSES = 5;
    private static final int MAX_KEYS = 4096;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int LOCK_COUNT = 64;

    private final Clock clock;
    private final Map<String, AttemptWindow> attempts = new ConcurrentHashMap<>();
    private final ReentrantLock[] locks = new ReentrantLock[LOCK_COUNT];
    private final Semaphore availableKeySlots = new Semaphore(MAX_KEYS);

    public InquiryRateLimiter(Clock clock) {
        this.clock = clock;
        for (int index = 0; index < locks.length; index++) {
            locks[index] = new ReentrantLock();
        }
    }

    public <T> T execute(String remoteAddress, Supplier<T> persistence) {
        String key = remoteAddress == null ? "" : remoteAddress;
        ReentrantLock lock = locks[Math.floorMod(key.hashCode(), locks.length)];
        lock.lock();
        try {
            Instant now = clock.instant();
            removeExpired(now);
            AttemptWindow current = attempts.get(key);
            if (current != null && current.count() >= MAX_SUCCESSES) {
                throw new RateLimitedException();
            }
            boolean reservedNewKey = current == null;
            if (reservedNewKey && !availableKeySlots.tryAcquire()) {
                // 信号量在不同分段锁之间原子预留容量，避免并发新 key 同时越过 size 检查。
                throw new RateLimitedException();
            }

            try {
                // 只有真实持久化成功返回后才增加计数；Supplier 抛错不会占用配额或 key 容量。
                T result = persistence.get();
                if (current == null) {
                    attempts.put(key, new AttemptWindow(now, 1));
                } else {
                    attempts.put(key, new AttemptWindow(current.startedAt(), current.count() + 1));
                }
                return result;
            } catch (RuntimeException | Error exception) {
                if (reservedNewKey) {
                    availableKeySlots.release();
                }
                throw exception;
            }
        } finally {
            lock.unlock();
        }
    }

    int trackedKeyCount() {
        return attempts.size();
    }

    private void removeExpired(Instant now) {
        for (Map.Entry<String, AttemptWindow> entry : attempts.entrySet()) {
            if (now.isBefore(entry.getValue().startedAt().plus(WINDOW))) {
                continue;
            }
            ReentrantLock entryLock = locks[Math.floorMod(entry.getKey().hashCode(), locks.length)];
            // 不等待正在持久化的 key；其请求完成后，下一次跨 key 扫描会再安全回收。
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

    private record AttemptWindow(Instant startedAt, int count) {
    }

    public static final class RateLimitedException extends RuntimeException {
    }
}
