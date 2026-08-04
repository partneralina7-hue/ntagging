package com.ntagging.inquiry;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 使用可调时钟验证询盘限流窗口恢复与跨 key 过期回收。 */
class InquiryRateLimiterTest {

    @Test
    void fiveSuccessesBlockSixthThenRecoverAfterFifteenMinutesAndCollectExpiredKeys() {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        InquiryRateLimiter limiter = new InquiryRateLimiter(clock);
        for (int attempt = 0; attempt < 5; attempt++) {
            int value = attempt;
            assertThat(limiter.execute("10.0.0.1", () -> value)).isNotNull();
        }
        assertThatThrownBy(() -> limiter.execute("10.0.0.1", () -> "sixth"))
                .isInstanceOf(InquiryRateLimiter.RateLimitedException.class);
        limiter.execute("10.0.0.2", () -> "second");
        assertThat(limiter.trackedKeyCount()).isEqualTo(2);

        clock.advance(Duration.ofMinutes(15));
        assertThat(limiter.execute("10.0.0.3", () -> "third")).isEqualTo("third");
        assertThat(limiter.execute("10.0.0.1", () -> "recovered")).isEqualTo("recovered");
        assertThat(limiter.trackedKeyCount()).isEqualTo(2);
    }

    @Test
    void randomRemoteAddressesCannotGrowTrackingStateBeyondFixedCapacity() {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        InquiryRateLimiter limiter = new InquiryRateLimiter(clock);
        for (int index = 0; index < 4096; index++) {
            limiter.execute("198.51.100." + index, () -> "stored");
        }
        assertThat(limiter.trackedKeyCount()).isEqualTo(4096);
        assertThatThrownBy(() -> limiter.execute("203.0.113.1", () -> "overflow"))
                .isInstanceOf(InquiryRateLimiter.RateLimitedException.class);
        assertThat(limiter.trackedKeyCount()).isEqualTo(4096);
    }

    @Test
    void concurrentNewKeysCannotRacePastFixedCapacity() throws Exception {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        InquiryRateLimiter limiter = new InquiryRateLimiter(clock);
        for (int index = 0; index < 4095; index++) {
            limiter.execute("192.0.2." + index, () -> "stored");
        }

        List<String> distinctStripeKeys = distinctStripeKeys(8);
        CyclicBarrier startBarrier = new CyclicBarrier(distinctStripeKeys.size());
        CountDownLatch releasePersistence = new CountDownLatch(1);
        AtomicInteger enteredPersistence = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(distinctStripeKeys.size());
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (String key : distinctStripeKeys) {
                futures.add(executor.submit(() -> {
                    try {
                        startBarrier.await(10, TimeUnit.SECONDS);
                        limiter.execute(key, () -> {
                            enteredPersistence.incrementAndGet();
                            try {
                                releasePersistence.await(10, TimeUnit.SECONDS);
                            } catch (Exception exception) {
                                throw new IllegalStateException(exception);
                            }
                            return "stored";
                        });
                        return true;
                    } catch (InquiryRateLimiter.RateLimitedException exception) {
                        return false;
                    }
                }));
            }
            // 旧实现会让不同分段锁同时通过容量检查；短暂等待它们进入持久化临界点后统一释放。
            for (int wait = 0; wait < 50 && enteredPersistence.get() < distinctStripeKeys.size(); wait++) {
                Thread.sleep(10);
            }
            releasePersistence.countDown();
            int successes = 0;
            for (Future<Boolean> future : futures) {
                if (future.get(20, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertThat(successes).isEqualTo(1);
            assertThat(limiter.trackedKeyCount()).isEqualTo(4096);
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void expiryCleanupCannotRemoveAKeyWhileItsPersistenceIsInFlight() throws Exception {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        InquiryRateLimiter limiter = new InquiryRateLimiter(clock);
        limiter.execute("198.51.100.old", () -> "initial");
        clock.advance(Duration.ofMinutes(14));
        for (int index = 0; index < 4095; index++) {
            limiter.execute("198.51.100.new." + index, () -> "stored");
        }
        clock.advance(Duration.ofSeconds(50));

        CountDownLatch enteredPersistence = new CountDownLatch(1);
        CountDownLatch releasePersistence = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> active = executor.submit(() -> limiter.execute("198.51.100.old", () -> {
                enteredPersistence.countDown();
                try {
                    releasePersistence.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                return "active";
            }));
            assertThat(enteredPersistence.await(10, TimeUnit.SECONDS)).isTrue();

            clock.advance(Duration.ofSeconds(10));
            assertThatThrownBy(() -> limiter.execute("203.0.113.replacement", () -> "replacement"))
                    .isInstanceOf(InquiryRateLimiter.RateLimitedException.class);
            releasePersistence.countDown();
            assertThat(active.get(10, TimeUnit.SECONDS)).isEqualTo("active");
            assertThat(limiter.execute("203.0.113.replacement", () -> "replacement"))
                    .isEqualTo("replacement");
            assertThat(limiter.trackedKeyCount()).isEqualTo(4096);
        } finally {
            releasePersistence.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private List<String> distinctStripeKeys(int count) {
        List<String> keys = new ArrayList<>();
        Set<Integer> stripes = new HashSet<>();
        for (int index = 0; keys.size() < count; index++) {
            String key = "203.0.113.concurrent." + index;
            int stripe = Math.floorMod(key.hashCode(), 64);
            if (stripes.add(stripe)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static final class AdjustableClock extends Clock {
        private volatile Instant instant;

        private AdjustableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
