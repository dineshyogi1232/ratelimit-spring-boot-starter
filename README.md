# ratelimit-spring-boot-starter

[![CI](https://github.com/ketanbage282/ratelimit-spring-boot-starter/actions/workflows/ci.yml/badge.svg)](https://github.com/ketanbage282/ratelimit-spring-boot-starter/actions/workflows/ci.yml)
[![](https://jitpack.io/v/ketanbage282/ratelimit-spring-boot-starter.svg)](https://jitpack.io/#ketanbage282/ratelimit-spring-boot-starter)

Annotation-driven rate limiting for Spring Boot. Add the dependency, put `@RateLimit` on a method, and you get 429 responses, Redis-backed limits shared across instances, and Micrometer metrics.

## Why this library?

- **Annotation-first:** one line per endpoint, with SpEL keys such as `#userId`
- **Distributed:** atomic Redis + Lua, so limits hold across many app instances
- **Safe by default:** if Redis goes down, you choose fail-open, fail-closed or in-memory fallback
- **Observable:** `ratelimit.requests` counter tagged by endpoint and result
- **Small:** no custom servers, no heavy dependencies

## Installation

Add the JitPack repository:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>
```

Then add the dependency:

```xml
<dependency>
  <groupId>com.github.ketanbage282.ratelimit-spring-boot-starter</groupId>
  <artifactId>ratelimit-spring-boot-starter</artifactId>
  <version>v0.1.0</version>
</dependency>
```

Requires Java 17+ and Spring Boot 3.x.

## Quick start

```java
@RateLimit(key = "#userId", limit = 100, window = "1m")
@GetMapping("/orders")
public List<Order> orders(@RequestParam String userId) { ... }
```

- `key`: a SpEL expression (empty means one shared limit per method)
- `limit`: maximum requests per window
- `window`: `500ms`, `30s`, `5m`, `1h` or `1d`

When the limit is exceeded, the client gets:

```
HTTP/1.1 429 Too Many Requests
Retry-After: 27
{"error":"rate_limit_exceeded","retryAfterSeconds":27}
```

## Try the demo

```bash
docker compose up --build
curl -i "http://localhost:8080/hello?userId=ketan"   # the 4th call within 30s returns 429
```

## Configuration

```yaml
ratelimit:
  enabled: true
  backend: redis            # redis | memory
  key-prefix: "rl:"
  on-failure: fail-open     # fail-open | fail-closed | fallback-to-memory
```

Keep Redis timeouts short so failure handling kicks in quickly:

```yaml
spring:
  data:
    redis:
      connect-timeout: 1s
      timeout: 1s
```

## Metrics

With Spring Boot Actuator and Micrometer on the classpath, the library records a `ratelimit.requests` counter tagged by `endpoint` and `result` (`allowed` or `blocked`):

```
GET /actuator/metrics/ratelimit.requests?tag=result:blocked
```

Expose the endpoint with `management.endpoints.web.exposure.include=health,metrics`.

## Benchmark

50 concurrent users for 30s, with k6, the demo app and Redis 7 (Docker) all on one machine:
Intel Core i7-8750H (6 cores / 12 threads), 16 GB RAM, Windows 11, JDK 26.

| Endpoint | req/s | avg | p95 | p99 |
|---|---|---|---|---|
| Baseline (no limit) | ~20,200 | 2.19 ms | 5.79 ms | 10.86 ms |
| `@RateLimit` (Redis) | ~10,800 | 4.27 ms | 7.50 ms | 11.97 ms |

The limiter adds roughly 2 ms on average (about 1 ms at p99), which is one Redis round trip per request.
Because the load generator, app and Redis share one machine, treat these as relative numbers, not absolute capacity.

Reproduce: `k6 run -e TARGET=limited bench/load-test.js`

## How it works

`@RateLimit` → AOP aspect → `RateLimiter` (Redis Lua script, wrapped by a failure-handling decorator, plus an in-memory implementation) → allowed, or 429 with `Retry-After`.

The Redis limiter uses a fixed window: an atomic `INCR` plus expiry in a single Lua script, one round trip per call.

## Limitations and roadmap

The fixed window allows short bursts around window boundaries, and the in-memory limiter does not yet evict old keys.

- [ ] Sliding window algorithm (#7)
- [ ] Eviction of old keys in the in-memory limiter (#1)
- [ ] Global servlet filter option (#8)
- [ ] Publish to Maven Central

Want to help? See the [good first issues](https://github.com/ketanbage282/ratelimit-spring-boot-starter/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) and read [CONTRIBUTING.md](CONTRIBUTING.md).

## Contributing

Issues and PRs are welcome. Build with `.\mvnw.cmd clean install` (`./mvnw clean install` on macOS/Linux). The Redis tests need Docker; without it they are skipped.

## License

Apache-2.0