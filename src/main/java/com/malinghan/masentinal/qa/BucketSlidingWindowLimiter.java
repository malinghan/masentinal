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

    static class Bucket {
        final AtomicLong count = new AtomicLong(0);
        volatile long windowStart;

        Bucket(long windowStart) {
            this.windowStart = windowStart;
        }

        void reset(long newWindowStart) {
            count.set(0);
            this.windowStart = newWindowStart;
        }
    }

    private final int maxRequests;
    private final long windowSizeMs;
    private final int bucketCount;
    private final long bucketSizeMs;
    private final AtomicReferenceArray<Bucket> buckets;

    public BucketSlidingWindowLimiter(int maxRequests, long windowSizeMs, int bucketCount) {
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
        this.bucketCount = bucketCount;
        this.bucketSizeMs = windowSizeMs / bucketCount;
        this.buckets = new AtomicReferenceArray<>(bucketCount);

        long now = System.currentTimeMillis();
        for (int i = 0; i < bucketCount; i++) {
            buckets.set(i, new Bucket(now - (long) (bucketCount - i) * bucketSizeMs));
        }
    }

    private Bucket getCurrentBucket(long now) {
        long currentWindowStart = now - (now % bucketSizeMs);
        int idx = (int) ((now / bucketSizeMs) % bucketCount);
        Bucket bucket = buckets.get(idx);

        if (bucket.windowStart == currentWindowStart) {
            return bucket;
        }

        synchronized (bucket) {
            if (bucket.windowStart != currentWindowStart) {
                bucket.reset(currentWindowStart);
            }
        }
        return bucket;
    }

    private long sumCurrentWindow(long now) {
        long windowStart = now - windowSizeMs;
        long total = 0;
        for (int i = 0; i < bucketCount; i++) {
            Bucket b = buckets.get(i);
            if (b.windowStart > windowStart) {
                total += b.count.get();
            }
        }
        return total;
    }

    public boolean tryAcquire() {
        long now = System.currentTimeMillis();
        if (sumCurrentWindow(now) >= maxRequests) {
            return false;
        }
        getCurrentBucket(now).count.incrementAndGet();
        return true;
    }

    public long currentCount() {
        return sumCurrentWindow(System.currentTimeMillis());
    }

    /** 打印当前所有格子状态（调试用） */
    public void printBuckets() {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSizeMs;
        System.out.println("  格子状态（当前时间=" + now + "ms，窗口起点=" + windowStart + "ms）：");
        for (int i = 0; i < bucketCount; i++) {
            Bucket b = buckets.get(i);
            boolean active = b.windowStart > windowStart;
            System.out.printf("    [格子%d] windowStart=%d count=%d %s%n",
                    i, b.windowStart, b.count.get(), active ? "✓有效" : "✗过期");
        }
        System.out.println("  窗口总计：" + sumCurrentWindow(now));
    }

    public static void main(String[] args) throws InterruptedException {
        // 1秒内最多 5 个请求，分成 4 个格子（每格 250ms）
        BucketSlidingWindowLimiter limiter = new BucketSlidingWindowLimiter(5, 1000, 4);

        System.out.println("=== 分格滑动窗口限流演示（Sentinel LeapArray 风格）===");
        System.out.println("规则：1秒内最多 5 个请求，分 4 个格子（每格 250ms）\n");

        System.out.println("【第一轮】快速发 8 个请求：");
        for (int i = 1; i <= 8; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("  请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }

        System.out.println("\n当前格子状态：");
        limiter.printBuckets();

        System.out.println("\n等待 1 秒，窗口滑动...\n");
        Thread.sleep(1000);

        System.out.println("窗口滑动后格子状态：");
        limiter.printBuckets();

        System.out.println("\n【第二轮】再发 3 个请求（应全部通过）：");
        for (int i = 9; i <= 11; i++) {
            boolean pass = limiter.tryAcquire();
            System.out.printf("  请求 #%d: %s  (窗口内计数=%d)%n",
                    i, pass ? "✓ 通过" : "✗ 限流", limiter.currentCount());
        }
    }
}
