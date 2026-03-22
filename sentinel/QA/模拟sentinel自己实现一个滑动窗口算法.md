# 滑动窗口算法：从原理到实现

## 一、核心思想

固定窗口的问题：在窗口边界处，两个窗口的请求可以叠加，实际通过量是阈值的 2 倍。

```
固定窗口（阈值=5）：
  [0s----1s] 5个请求通过  [1s----2s] 5个请求通过
              ↑
         0.9s~1.1s 这 200ms 内实际通过了 10 个请求
```

滑动窗口的解法：**窗口随时间持续向前滑动**，始终统计"最近 N 秒"内的请求数，消除边界效应。

```
滑动窗口（阈值=5，窗口=1s）：

时间轴：  0    0.2  0.4  0.6  0.8  1.0  1.2  1.4
          |----|----|----|----|----|----|----|----|
请求：     ●    ●    ●    ●    ●              ●
                                    ↑
                               t=1.0s 时，窗口向右滑动
                               统计 [0s, 1s] → 5个，刚好满
                               t=1.2s 时，统计 [0.2s, 1.2s] → 4个，可以通过
```

---

## 二、两种实现方式

### 方式1：精确滑动窗口（记录每个请求时间戳）

```
数据结构：有序队列，存储每个请求的时间戳

t=0.5s 来了请求：队列 = [0.1, 0.2, 0.3, 0.4, 0.5]
t=1.2s 来了请求：
  1. 清除 < (1.2 - 1.0) = 0.2s 的时间戳
  2. 队列 = [0.2, 0.3, 0.4, 0.5] → 4个 < 阈值5，放行
  3. 队列 = [0.2, 0.3, 0.4, 0.5, 1.2]
```

**优点**：精确
**缺点**：每个请求都要存一条记录，高并发下内存占用大

### 方式2：分格滑动窗口（Sentinel 的做法）

将时间窗口切成 N 个小格子（bucket），每个格子统计该时间段内的请求数。

```
窗口=1s，分成 4 个格子，每格 250ms：

格子:  [0~250ms] [250~500ms] [500~750ms] [750~1000ms]
计数:     3          2           1            0        → 总计 6

时间推进到 1100ms，窗口滑动：
格子:  [250~500ms] [500~750ms] [750~1000ms] [1000~1250ms]
计数:     2           1            0              1       → 总计 4
```

**优点**：内存固定（只有 N 个格子），性能好
**缺点**：有轻微误差（格子内的请求被均摊）

---

## 三、完整代码实现

### 3.1 精确滑动窗口（本地限流）

```java
package com.malinghan.masentinal.qa;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 精确滑动窗口限流器（本地，基于时间戳队列）
 *
 * 原理：维护一个有序队列，存储每个请求的时间戳。
 *       每次请求到来时，清除窗口外的旧时间戳，
 *       判断队列大小是否超过阈值。
 *
 * 适用：单机限流，请求量不大，需要精确控制
 */
public class SlidingWindowRateLimiter {

    private final int maxRequests;      // 窗口内最大请求数
    private final long windowSizeMs;    // 窗口大小（毫秒）
    private final Deque<Long> timestamps = new ArrayDeque<>();
    private final ReentrantLock lock = new ReentrantLock();

    public SlidingWindowRateLimiter(int maxRequests, long windowSizeMs) {
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
    }

    /**
     * 尝试获取令牌
     * @return true=放行，false=限流
     */
    public boolean tryAcquire() {
        long now = System.currentTimeMillis();
        lock.lock();
        try {
            // 1. 清除窗口外的旧时间戳
            long windowStart = now - windowSizeMs;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= windowStart) {
                timestamps.pollFirst();
            }

            // 2. 判断当前窗口内的请求数
            if (timestamps.size() < maxRequests) {
                timestamps.addLast(now);  // 3. 记录本次请求
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /** 当前窗口内的请求数（用于监控） */
    public int currentCount() {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;
        lock.lock();
        try {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= windowStart) {
                timestamps.pollFirst();
            }
            return timestamps.size();
        } finally {
            lock.unlock();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        // 1秒内最多 5 个请求
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(5, 1000);

        System.out.println("=== 精确滑动窗口限流演示 ===");
        System.out.println("规则：1秒内最多 5 个请求\n");

        // 快速发 8 个请求
        for (int i = 1; i <= 8; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }

        System.out.println("\n等待 1 秒，窗口滑动...\n");
        Thread.sleep(1000);

        // 再发 3 个请求，应该全部通过
        for (int i = 9; i <= 11; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }
    }
}
```

---

### 3.2 分格滑动窗口（Sentinel 风格，本地限流）

```java
package com.malinghan.masentinal.qa;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * 分格滑动窗口限流器（Sentinel LeapArray 简化版）
 *
 * 原理：将时间窗口切成 N 个格子（bucket），每个格子统计该时间段的请求数。
 *       时间推进时，过期的格子被清零复用（环形数组）。
 *
 * 适用：高并发本地限流，内存占用固定，性能极好
 */
public class BucketSlidingWindowLimiter {

    /** 单个时间格子 */
    static class Bucket {
        final AtomicLong count = new AtomicLong(0);
        volatile long windowStart;  // 该格子对应的时间窗口起始时间

        Bucket(long windowStart) {
            this.windowStart = windowStart;
        }

        void reset(long newWindowStart) {
            count.set(0);
            this.windowStart = newWindowStart;
        }
    }

    private final int maxRequests;          // 窗口内最大请求数
    private final long windowSizeMs;        // 总窗口大小（毫秒）
    private final int bucketCount;          // 格子数量
    private final long bucketSizeMs;        // 每个格子的时间长度
    private final AtomicReferenceArray<Bucket> buckets;

    public BucketSlidingWindowLimiter(int maxRequests, long windowSizeMs, int bucketCount) {
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
        this.bucketCount = bucketCount;
        this.bucketSizeMs = windowSizeMs / bucketCount;
        this.buckets = new AtomicReferenceArray<>(bucketCount);

        // 初始化所有格子
        long now = System.currentTimeMillis();
        for (int i = 0; i < bucketCount; i++) {
            buckets.set(i, new Bucket(now - (bucketCount - i) * bucketSizeMs));
        }
    }

    /**
     * 获取当前时间对应的格子，过期则清零复用
     */
    private Bucket getCurrentBucket(long now) {
        // 当前时间对应的格子起始时间
        long currentWindowStart = now - (now % bucketSizeMs);
        // 格子索引（环形）
        int idx = (int) ((now / bucketSizeMs) % bucketCount);

        Bucket bucket = buckets.get(idx);

        if (bucket.windowStart == currentWindowStart) {
            // 格子时间匹配，直接返回
            return bucket;
        }

        // 格子已过期，清零复用
        synchronized (bucket) {
            if (bucket.windowStart != currentWindowStart) {
                bucket.reset(currentWindowStart);
            }
        }
        return bucket;
    }

    /**
     * 统计当前窗口内所有格子的请求总数
     */
    private long sumCurrentWindow(long now) {
        long windowStart = now - windowSizeMs;
        long total = 0;
        for (int i = 0; i < bucketCount; i++) {
            Bucket b = buckets.get(i);
            // 只统计在当前窗口内的格子
            if (b.windowStart > windowStart) {
                total += b.count.get();
            }
        }
        return total;
    }

    /**
     * 尝试获取令牌
     */
    public boolean tryAcquire() {
        long now = System.currentTimeMillis();
        long current = sumCurrentWindow(now);

        if (current >= maxRequests) {
            return false;
        }

        // 当前格子计数 +1
        getCurrentBucket(now).count.incrementAndGet();
        return true;
    }

    /** 当前窗口请求数（用于监控） */
    public long currentCount() {
        return sumCurrentWindow(System.currentTimeMillis());
    }

    public static void main(String[] args) throws InterruptedException {
        // 1秒内最多 5 个请求，分成 4 个格子（每格 250ms）
        BucketSlidingWindowLimiter limiter = new BucketSlidingWindowLimiter(5, 1000, 4);

        System.out.println("=== 分格滑动窗口限流演示 ===");
        System.out.println("规则：1秒内最多 5 个请求，分 4 个格子（每格 250ms）\n");

        for (int i = 1; i <= 8; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }

        System.out.println("\n等待 1 秒，窗口滑动...\n");
        Thread.sleep(1000);

        for (int i = 9; i <= 11; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }
    }
}
```

---

### 3.3 Redis 滑动窗口限流（分布式）

```java
package com.malinghan.masentinal.qa;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.Pipeline;

/**
 * Redis 滑动窗口限流器（分布式）
 *
 * 原理：用 Redis Sorted Set（有序集合）存储请求时间戳。
 *       score = 时间戳，member = 唯一请求ID
 *       每次请求：
 *         1. 删除窗口外的旧记录（ZREMRANGEBYSCORE）
 *         2. 统计当前窗口内的记录数（ZCARD）
 *         3. 未超限则添加本次请求（ZADD）
 *         4. 设置 key 过期时间（EXPIRE）
 *
 * 适用：分布式限流，多实例共享同一个限流计数
 *
 * 注意：生产环境建议用 Lua 脚本保证原子性
 */
public class RedisSlideWindowLimiter {

    private final Jedis jedis;
    private final int maxRequests;
    private final long windowSizeMs;

    public RedisSlideWindowLimiter(Jedis jedis, int maxRequests, long windowSizeMs) {
        this.jedis = jedis;
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
    }

    /**
     * 尝试获取令牌（非原子版本，演示用）
     *
     * @param key 限流 key（如 "rate:userId:123" 或 "rate:api:/order/create"）
     */
    public boolean tryAcquire(String key) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;

        Pipeline pipeline = jedis.pipelined();
        // 1. 删除窗口外的旧记录
        pipeline.zremrangeByScore(key, 0, windowStart);
        // 2. 统计当前窗口内的记录数
        var countResponse = pipeline.zcard(key);
        pipeline.sync();

        long count = countResponse.get();
        if (count >= maxRequests) {
            return false;
        }

        // 3. 添加本次请求（score=时间戳，member=时间戳+随机数保证唯一）
        String member = now + "-" + Thread.currentThread().getId();
        jedis.zadd(key, now, member);
        // 4. 设置过期时间，防止 key 永久占用内存
        jedis.pexpire(key, windowSizeMs * 2);

        return true;
    }

    /**
     * 原子版本（Lua 脚本，生产推荐）
     *
     * Lua 脚本在 Redis 中原子执行，避免并发竞争
     */
    private static final String LUA_SCRIPT = """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local window_start = tonumber(ARGV[2])
            local max_requests = tonumber(ARGV[3])
            local expire_ms = tonumber(ARGV[4])
            local member = ARGV[5]

            -- 1. 删除窗口外的旧记录
            redis.call('ZREMRANGEBYSCORE', key, 0, window_start)

            -- 2. 统计当前窗口内的记录数
            local count = redis.call('ZCARD', key)

            -- 3. 判断是否超限
            if count >= max_requests then
                return 0
            end

            -- 4. 添加本次请求
            redis.call('ZADD', key, now, member)

            -- 5. 设置过期时间
            redis.call('PEXPIRE', key, expire_ms)

            return 1
            """;

    public boolean tryAcquireAtomic(String key) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;
        String member = now + "-" + Thread.currentThread().getId();

        Object result = jedis.eval(
                LUA_SCRIPT,
                1,
                key,
                String.valueOf(now),
                String.valueOf(windowStart),
                String.valueOf(maxRequests),
                String.valueOf(windowSizeMs * 2),
                member
        );

        return Long.parseLong(result.toString()) == 1L;
    }

    /**
     * 使用示例（需要本地 Redis）
     */
    public static void main(String[] args) {
        System.out.println("=== Redis 滑动窗口限流演示 ===");
        System.out.println("需要本地 Redis（localhost:6379）\n");

        try (Jedis jedis = new Jedis("localhost", 6379)) {
            RedisSlideWindowLimiter limiter =
                    new RedisSlideWindowLimiter(jedis, 5, 1000);

            String key = "rate:demo:user:1";
            jedis.del(key);  // 清除旧数据

            System.out.println("规则：1秒内最多 5 个请求（Lua 原子版本）\n");

            for (int i = 1; i <= 8; i++) {
                boolean pass = limiter.tryAcquireAtomic(key);
                long count = jedis.zcard(key);
                System.out.printf("请求 #%d: %s  (Redis ZSET 大小=%d)%n",
                        i, pass ? "✓ 通过" : "✗ 限流", count);
            }

            System.out.println("\n等待 1 秒，窗口滑动...\n");
            Thread.sleep(1000);

            for (int i = 9; i <= 11; i++) {
                boolean pass = limiter.tryAcquireAtomic(key);
                long count = jedis.zcard(key);
                System.out.printf("请求 #%d: %s  (Redis ZSET 大小=%d)%n",
                        i, pass ? "✓ 通过" : "✗ 限流", count);
            }
        } catch (Exception e) {
            System.out.println("Redis 连接失败: " + e.getMessage());
            System.out.println("请启动本地 Redis 后重试");
        }
    }
}
```

---

## 四、限流过程图解

### 4.1 精确滑动窗口（时间戳队列）

```
阈值=5，窗口=1000ms

时间轴（ms）：
0    100  200  300  400  500  600  700  800  900  1000 1100 1200
|    |    |    |    |    |    |    |    |    |    |    |    |

请求到达：
t=100  队列=[100]                              计数=1 ✓
t=200  队列=[100,200]                          计数=2 ✓
t=300  队列=[100,200,300]                      计数=3 ✓
t=400  队列=[100,200,300,400]                  计数=4 ✓
t=500  队列=[100,200,300,400,500]              计数=5 ✓
t=600  队列=[100,200,300,400,500] → 计数=5 ✗ 限流
t=700  队列=[100,200,300,400,500] → 计数=5 ✗ 限流

t=1100 到来：
  窗口=[100ms, 1100ms]
  清除 ≤ 100ms 的记录：删除 t=100
  队列=[200,300,400,500]                       计数=4 ✓
  加入 1100：队列=[200,300,400,500,1100]

t=1200 到来：
  窗口=[200ms, 1200ms]
  清除 ≤ 200ms 的记录：删除 t=200
  队列=[300,400,500,1100]                      计数=4 ✓
  加入 1200：队列=[300,400,500,1100,1200]
```

### 4.2 分格滑动窗口（环形数组）

```
阈值=5，窗口=1000ms，4个格子（每格250ms）

初始状态（t=0ms）：
┌──────────┬──────────┬──────────┬──────────┐
│  格子0   │  格子1   │  格子2   │  格子3   │
│ 0~250ms  │250~500ms │500~750ms │750~1000ms│
│  count=0 │  count=0 │  count=0 │  count=0 │
└──────────┴──────────┴──────────┴──────────┘
                                              总计=0

t=100ms 来了3个请求：
┌──────────┬──────────┬──────────┬──────────┐
│  格子0   │  格子1   │  格子2   │  格子3   │
│ 0~250ms  │250~500ms │500~750ms │750~1000ms│
│  count=3 │  count=0 │  count=0 │  count=0 │
└──────────┴──────────┴──────────┴──────────┘
                                              总计=3 ✓

t=400ms 来了2个请求：
┌──────────┬──────────┬──────────┬──────────┐
│  格子0   │  格子1   │  格子2   │  格子3   │
│ 0~250ms  │250~500ms │500~750ms │750~1000ms│
│  count=3 │  count=2 │  count=0 │  count=0 │
└──────────┴──────────┴──────────┴──────────┘
                                              总计=5 ✓（刚好满）

t=600ms 来了1个请求：
  总计=5 ≥ 阈值5 → ✗ 限流

t=1100ms 来了1个请求：
  窗口=[100ms, 1100ms]
  格子0（0~250ms）已过期，清零复用为（1000~1250ms）
┌──────────┬──────────┬──────────┬──────────┐
│  格子0   │  格子1   │  格子2   │  格子3   │
│1000~1250 │250~500ms │500~750ms │750~1000ms│
│  count=1 │  count=2 │  count=0 │  count=0 │
└──────────┴──────────┴──────────┴──────────┘
  统计窗口内（>100ms）的格子：格子1(2) + 格子3(0) + 格子0(1) = 3 ✓
```

### 4.3 Redis 滑动窗口（Sorted Set）

```
key="rate:user:1"，阈值=5，窗口=1000ms

Redis Sorted Set 结构：
  score（时间戳ms） → member（唯一ID）

t=100ms 请求到来：
  ZREMRANGEBYSCORE key 0 -900   → 删除 ≤ -900ms 的记录（无）
  ZCARD key                     → 0 < 5，放行
  ZADD key 100 "100-tid1"
  ZSET: {100:"100-tid1"}

t=500ms 请求到来（已有4条）：
  ZSET: {100:"100-tid1", 200:"200-tid2", 300:"300-tid3", 400:"400-tid4"}
  ZREMRANGEBYSCORE key 0 -500   → 删除 ≤ -500ms 的记录（无）
  ZCARD key                     → 4 < 5，放行
  ZADD key 500 "500-tid5"
  ZSET: {100,200,300,400,500}   → 5条

t=600ms 请求到来：
  ZREMRANGEBYSCORE key 0 -400   → 删除 ≤ -400ms 的记录（无）
  ZCARD key                     → 5 ≥ 5，✗ 限流

t=1100ms 请求到来：
  窗口=[100ms, 1100ms]
  ZREMRANGEBYSCORE key 0 100    → 删除 score ≤ 100 的记录
  ZSET: {200,300,400,500}       → 4条
  ZCARD key                     → 4 < 5，放行
  ZADD key 1100 "1100-tid6"
  ZSET: {200,300,400,500,1100}  → 5条
```

---

## 五、三种方案对比

| 维度 | 精确滑动窗口 | 分格滑动窗口 | Redis 滑动窗口 |
|------|------------|------------|--------------|
| 精确度 | 精确 | 有轻微误差（格子粒度） | 精确 |
| 内存占用 | 随请求量增长 | 固定（N个格子） | Redis 内存 |
| 性能 | 中（需要清理队列） | 高（原子计数器） | 中（网络 RTT） |
| 分布式支持 | ✗ | ✗ | ✓ |
| 超时控制 | ✗ | ✗ | ✓（EXPIRE） |
| 实现复杂度 | 低 | 中 | 中 |
| 适用场景 | 单机，低并发，精确 | 单机，高并发 | 分布式，多实例 |

---

## 六、与 Sentinel 的对应关系

```
Sentinel LeapArray  ≈  分格滑动窗口

LeapArray 参数：
  intervalInMs   = 总窗口大小（默认 1000ms）
  sampleCount    = 格子数量（默认 2）
  windowLengthMs = 每格大小 = intervalInMs / sampleCount = 500ms

格子索引计算：
  idx = (currentTime / windowLengthMs) % sampleCount

格子是否过期：
  bucket.windowStart != (currentTime - currentTime % windowLengthMs)
  → 过期则清零复用（reset）

统计当前窗口：
  遍历所有格子，累加 windowStart > (now - intervalInMs) 的格子
```

Sentinel 在此基础上还扩展了：
- `MetricBucket`：每个格子存储 PASS/BLOCK/RT/EXCEPTION 多维度数据
- `OccupyTimeoutProperty`：支持预占（排队等待模式）
- 线程安全的 CAS 更新格子

---

## 七、选型建议

```
单机应用，请求量 < 1万/秒
    └── 精确滑动窗口（SlidingWindowRateLimiter）

单机应用，请求量 > 1万/秒
    └── 分格滑动窗口（BucketSlidingWindowLimiter）
        或直接用 Sentinel（已内置 LeapArray）

分布式应用，多实例共享限流
    └── Redis 滑动窗口（RedisSlideWindowLimiter，Lua 原子版本）

已有 Spring Cloud Alibaba
    └── 直接用 Sentinel，无需自己实现
```
