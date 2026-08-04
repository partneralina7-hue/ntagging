package com.ntagging.security;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证限流窗口过期和跨 key 回收，不依赖等待真实时间。 */
class LoginAttemptServiceTest {

    @Test
    void sameAddressIsBlockedAfterThirtyFailuresAcrossRandomUsernamesAndSuccessClearsAddressWindow() {
        LoginAttemptService service = new LoginAttemptService(Clock.systemUTC());
        String remoteAddress = "198.51.100.30";

        for (int attempt = 0; attempt < 29; attempt++) {
            assertThat(service.isBlocked("random-" + attempt, remoteAddress)).isFalse();
            service.recordFailure("random-" + attempt, remoteAddress);
        }
        assertThat(service.isBlocked("valid-admin", remoteAddress)).isFalse();
        service.clear("valid-admin", remoteAddress);

        for (int attempt = 0; attempt < 30; attempt++) {
            String username = "after-success-" + attempt;
            assertThat(service.isBlocked(username, remoteAddress)).isFalse();
            service.recordFailure(username, remoteAddress);
        }
        assertThat(service.isBlocked("thirty-first", remoteAddress)).isTrue();
    }

    @Test
    void oversizedUsernameIsFoldedBeforeItCanBecomeStoredKeyMaterial() throws Exception {
        LoginAttemptService service = new LoginAttemptService(Clock.systemUTC());
        String sensitiveOversizedUsername = "sensitive-marker-" + "x".repeat(5000);

        service.isBlocked(sensitiveOversizedUsername, "198.51.100.31");
        service.recordFailure(sensitiveOversizedUsername, "198.51.100.31");

        assertThat(attemptMap(service).keySet().toString()).doesNotContain("sensitive-marker");
    }

    @Test
    void randomAndConcurrentKeysNeverExceedGlobalCapacity() throws Exception {
        LoginAttemptService service = new LoginAttemptService(Clock.systemUTC());
        int requestCount = 5000;
        ExecutorService executor = Executors.newFixedThreadPool(24);
        CountDownLatch start = new CountDownLatch(1);
        try {
            for (int index = 0; index < requestCount; index++) {
                int value = index;
                executor.submit(() -> {
                    start.await();
                    String address = "198.18." + (value / 256) + "." + (value % 256);
                    service.withKeyLock("random-" + value, address, () -> {
                        if (!service.isBlocked("random-" + value, address)) {
                            service.recordFailure("random-" + value, address);
                        }
                        return null;
                    });
                    return null;
                });
            }
            start.countDown();
            executor.shutdown();
            assertThat(executor.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        } finally {
            executor.shutdownNow();
        }

        assertThat(service.trackedKeyCount()).isEqualTo(4096);
        assertThat(service.isBlocked("capacity-probe", "203.0.113.250")).isTrue();
    }

    @Test
    void expiredEntriesRecoverAndAreRemovedWhenAnotherKeyArrives() throws Exception {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        LoginAttemptService service = new LoginAttemptService(clock);
        for (int attempt = 0; attempt < 5; attempt++) {
            service.recordFailure("first-admin", "127.0.0.81");
        }
        service.recordFailure("second-admin", "127.0.0.82");
        assertThat(service.isBlocked("first-admin", "127.0.0.81")).isTrue();
        assertThat(attemptMap(service)).hasSize(4);

        clock.advance(Duration.ofMinutes(15));
        service.recordFailure("third-admin", "127.0.0.83");

        assertThat(attemptMap(service)).hasSize(2);
        assertThat(attemptMap(service).keySet().toString()).contains("third-admin");
        assertThat(service.isBlocked("first-admin", "127.0.0.81")).isFalse();
    }

    @SuppressWarnings("unchecked")
    private Map<Object, Object> attemptMap(LoginAttemptService service) throws Exception {
        Field field = LoginAttemptService.class.getDeclaredField("attempts");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(service);
    }

    private static final class AdjustableClock extends Clock {

        private Instant instant;

        private AdjustableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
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
