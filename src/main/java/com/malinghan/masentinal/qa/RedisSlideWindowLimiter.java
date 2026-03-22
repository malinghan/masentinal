package com.malinghan.masentinal.qa;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;

/**
 * Redis 滑动窗口限流器（分布式）
 *
 * 原理：用 Redis Sorted Set 存储请求时间戳。
 *       score = 时间戳，member = 唯一请求ID
 *
 * 两种实现：
 *   1. tryAcquire()       - 非原子版本（演示用）
 *   2. tryAcquireAtomic() - Lua 脚本版本（原子，生产推荐）
 *
 * 适用：分布式限流，多实例共享同一个限流计数
 *
 * 使用方式（Spring Bean）：
 *   @Autowired StringRedisTemplate redisTemplate;
 *   RedisSlideWindowLimiter limiter = new RedisSlideWindowLimiter(redisTemplate, 5, 1000);
 *   boolean pass = limiter.tryAcquireAtomic("rate:user:123");
 */
public class RedisSlideWindowLimiter {

    private final StringRedisTemplate redisTemplate;
    private final int maxRequests;
    private final long windowSizeMs;

    // Lua 脚本：原子执行，避免并发竞争（生产推荐）
    private static final DefaultRedisScript<Long> LUA_SCRIPT;

    static {
        LUA_SCRIPT = new DefaultRedisScript<>();
        LUA_SCRIPT.setResultType(Long.class);
        LUA_SCRIPT.setScriptText("""
                local key          = KEYS[1]
                local now          = tonumber(ARGV[1])
                local window_start = tonumber(ARGV[2])
                local max_requests = tonumber(ARGV[3])
                local expire_ms    = tonumber(ARGV[4])
                local member       = ARGV[5]

                -- 1. 删除窗口外的旧记录
                redis.call('ZREMRANGEBYSCORE', key, 0, window_start)

                -- 2. 统计当前窗口内的记录数
                local count = redis.call('ZCARD', key)

                -- 3. 超限则拒绝
                if count >= max_requests then
                    return 0
                end

                -- 4. 添加本次请求，设置过期时间
                redis.call('ZADD', key, now, member)
                redis.call('PEXPIRE', key, expire_ms)
                return 1
                """);
    }

    public RedisSlideWindowLimiter(StringRedisTemplate redisTemplate,
                                   int maxRequests, long windowSizeMs) {
        this.redisTemplate = redisTemplate;
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
    }

    /**
     * 原子版本（Lua 脚本，生产推荐）
     *
     * @param key 限流 key，例如：
     *            "rate:user:123"          → 用户级限流
     *            "rate:api:/order/create" → 接口级限流
     *            "rate:sms:13800138000"   → 短信限频
     */
    public boolean tryAcquireAtomic(String key) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;
        String member = now + "-" + Thread.currentThread().getId();

        Long result = redisTemplate.execute(
                LUA_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(now),
                String.valueOf(windowStart),
                String.valueOf(maxRequests),
                String.valueOf(windowSizeMs * 2),
                member
        );

        return result != null && result == 1L;
    }

    /**
     * 查询当前窗口内的请求数（用于监控）
     */
    public long currentCount(String key) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;
        // 先清理过期记录
        redisTemplate.opsForZSet().removeRangeByScore(key, 0, windowStart);
        Long count = redisTemplate.opsForZSet().zCard(key);
        return count == null ? 0 : count;
    }

    /**
     * 独立运行演示（不依赖 Spring 容器）
     *
     * 运行前提：本地启动 Redis
     *   docker run -d -p 6379:6379 redis
     */
    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Redis 滑动窗口限流演示 ===");
        System.out.println("本类需要注入 StringRedisTemplate，请在 Spring 容器中使用。");
        System.out.println();
        System.out.println("使用示例：");
        System.out.println("  RedisSlideWindowLimiter limiter =");
        System.out.println("      new RedisSlideWindowLimiter(redisTemplate, 5, 1000);");
        System.out.println();
        System.out.println("  // 用户级限流：用户 123，1秒内最多 5 次");
        System.out.println("  boolean pass = limiter.tryAcquireAtomic(\"rate:user:123\");");
        System.out.println();
        System.out.println("  // 短信限频：手机号，1分钟内最多 1 条");
        System.out.println("  RedisSlideWindowLimiter smsLimiter =");
        System.out.println("      new RedisSlideWindowLimiter(redisTemplate, 1, 60_000);");
        System.out.println("  boolean canSend = smsLimiter.tryAcquireAtomic(\"rate:sms:13800138000\");");
    }
}
