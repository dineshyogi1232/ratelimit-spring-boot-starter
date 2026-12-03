package io.github.ketanbage282.ratelimit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

import java.lang.reflect.Method;
import java.time.Duration;

@Aspect
public class RateLimitAspect {

    private final RateLimiter limiter;
    private final KeyResolver keyResolver;
    private final RateLimitListener listener; // may be null

    public RateLimitAspect(RateLimiter limiter, KeyResolver keyResolver) {
        this(limiter, keyResolver, null);
    }

    public RateLimitAspect(RateLimiter limiter, KeyResolver keyResolver, RateLimitListener listener) {
        this.limiter = limiter;
        this.keyResolver = keyResolver;
        this.listener = listener;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint pjp, RateLimit rateLimit) throws Throwable {
        var method = ((MethodSignature) pjp.getSignature()).getMethod();
        Duration window = validate(rateLimit, method);
        String key = keyResolver.resolve(rateLimit.key(), method, pjp.getArgs(), pjp.getTarget());

        RateLimitResult result = limiter.tryAcquire(key, rateLimit.limit(), window);

        if (listener != null) {
            listener.onResult(method.getDeclaringClass().getSimpleName() + "." + method.getName(),
                    result.allowed());
        }
        if (!result.allowed()) {
            throw new RateLimitExceededException(result.retryAfterSeconds());
        }
        return pjp.proceed();
    }

    /**
     * Checks the annotation values and returns the parsed window, so a bad
     * configuration fails with a message that names the offending method.
     */
    private static Duration validate(RateLimit rateLimit, Method method) {
        String where = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        if (rateLimit.limit() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid @RateLimit on " + where + ": limit must be greater than 0 but was " + rateLimit.limit());
        }
        Duration window;
        try {
            window = DurationParser.parse(rateLimit.window());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid @RateLimit on " + where + ": " + e.getMessage(), e);
        }
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException(
                    "Invalid @RateLimit on " + where + ": window must be greater than 0 but was '"
                            + rateLimit.window() + "'");
        }
        return window;
    }
}
