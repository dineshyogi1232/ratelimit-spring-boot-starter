package io.github.ketanbage282.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitAspectTest {

    public static class Service {
        @RateLimit(key = "#userId", limit = 2, window = "1m")
        public String call(String userId) {
            return "ok";
        }
    }

    private Service proxy() {
        var factory = new AspectJProxyFactory(new Service());
        factory.addAspect(new RateLimitAspect(new InMemoryRateLimiter(), new KeyResolver()));
        return factory.getProxy();
    }

    @Test
    void blocksAfterLimitPerKey() {
        Service s = proxy();
        assertThat(s.call("u1")).isEqualTo("ok");
        assertThat(s.call("u1")).isEqualTo("ok");
        assertThatThrownBy(() -> s.call("u1")).isInstanceOf(RateLimitExceededException.class);
        assertThat(s.call("u2")).isEqualTo("ok");   // different key, own limit
    }

    @Test
    void parsesDurations() {
        assertThat(DurationParser.parse("30s")).isEqualTo(Duration.ofSeconds(30));
        assertThat(DurationParser.parse("5m")).isEqualTo(Duration.ofMinutes(5));
        assertThat(DurationParser.parse("1h")).isEqualTo(Duration.ofHours(1));
    }

    public static class MisconfiguredService {
        @RateLimit(limit = 0)
        public String zeroLimit() {
            return "ok";
        }

        @RateLimit(limit = -5)
        public String negativeLimit() {
            return "ok";
        }

        @RateLimit(window = "abc")
        public String badWindow() {
            return "ok";
        }

        @RateLimit(window = "0s")
        public String zeroWindow() {
            return "ok";
        }

        @RateLimit(window = "-5s")
        public String negativeWindow() {
            return "ok";
        }

        @RateLimit(window = "")
        public String emptyWindow() {
            return "ok";
        }

        @RateLimit(limit = 3, window = "10s")
        public String valid() {
            return "ok";
        }
    }

    private MisconfiguredService misconfigured() {
        var factory = new AspectJProxyFactory(new MisconfiguredService());
        factory.addAspect(new RateLimitAspect(new InMemoryRateLimiter(), new KeyResolver()));
        return factory.getProxy();
    }

    @Test
    void rejectsNonPositiveLimit() {
        MisconfiguredService s = misconfigured();
        assertThatThrownBy(s::zeroLimit)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MisconfiguredService.zeroLimit")
                .hasMessageContaining("limit must be greater than 0 but was 0");
        assertThatThrownBy(s::negativeLimit)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit must be greater than 0 but was -5");
    }

    @Test
    void rejectsUnparsableWindow() {
        MisconfiguredService s = misconfigured();
        assertThatThrownBy(s::badWindow)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MisconfiguredService.badWindow")
                .hasMessageContaining("Invalid window 'abc'");
        assertThatThrownBy(s::emptyWindow)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MisconfiguredService.emptyWindow");
    }

    @Test
    void rejectsNonPositiveWindow() {
        MisconfiguredService s = misconfigured();
        assertThatThrownBy(s::zeroWindow)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window must be greater than 0 but was '0s'");
        assertThatThrownBy(s::negativeWindow)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window must be greater than 0 but was '-5s'");
    }

    @Test
    void acceptsValidSettings() {
        assertThat(misconfigured().valid()).isEqualTo("ok");
    }
}
