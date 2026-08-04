package com.ntagging.security;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证限流窗口过期和跨 key 回收，不依赖等待真实时间。 */
class LoginAttemptServiceTest {

    @Test
    void expiredEntriesRecoverAndAreRemovedWhenAnotherKeyArrives() throws Exception {
        AdjustableClock clock = new AdjustableClock(Instant.parse("2026-08-04T12:00:00Z"));
        LoginAttemptService service = new LoginAttemptService(clock);
        for (int attempt = 0; attempt < 5; attempt++) {
            service.recordFailure("first-admin", "127.0.0.81");
        }
        service.recordFailure("second-admin", "127.0.0.82");
        assertThat(service.isBlocked("first-admin", "127.0.0.81")).isTrue();
        assertThat(attemptMap(service)).hasSize(2);

        clock.advance(Duration.ofMinutes(15));
        service.recordFailure("third-admin", "127.0.0.83");

        assertThat(service.isBlocked("first-admin", "127.0.0.81")).isFalse();
        assertThat(attemptMap(service)).hasSize(1);
        assertThat(attemptMap(service).keySet().iterator().next().toString()).contains("third-admin");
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
