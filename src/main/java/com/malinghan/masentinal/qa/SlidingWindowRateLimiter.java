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

    private final int maxRequests;
    private final long windowSizeMs;
    private final Deque<Long> timestamps = new ArrayDeque<>();
    private final ReentrantLock lock = new ReentrantLock();

    public SlidingWindowRateLimiter(int maxRequests, long windowSizeMs) {
        this.maxRequests = maxRequests;
        this.windowSizeMs = windowSizeMs;
    }

    public boolean tryAcquire() {
        long now = System.currentTimeMillis();
        lock.lock();
        try {
            long windowStart = now - windowSizeMs;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= windowStart) {
                timestamps.pollFirst();
            }
            if (timestamps.size() < maxRequests) {
                timestamps.addLast(now);
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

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
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(5, 1000);

        System.out.println("=== 精确滑动窗口限流演示 ===");
        System.out.println("规则：1秒内最多 5 个请求\n");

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
