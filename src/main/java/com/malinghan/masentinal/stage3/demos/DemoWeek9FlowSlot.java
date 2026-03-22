package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;

import java.util.Arrays;
import java.util.Collections;

/**
 * Week 9 Demo 3: FlowSlot 判断逻辑追踪
 *
 * 目标：通过不同规则配置，观察 FlowSlot 的三种流控效果
 *
 * FlowSlot.passCheck() 判断流程：
 *   1. 检查 limitApp（来源匹配）
 *   2. 根据 strategy 选择统计节点（直接/关联/链路）
 *   3. 根据 grade 获取当前值（QPS / 线程数）
 *   4. 根据 controlBehavior 决定行为：
 *      - FAST_FAIL(0)：当前值 >= count → 直接拒绝
 *      - WARM_UP(1)：冷启动，阈值从 count/3 逐渐升到 count
 *      - RATE_LIMITER(2)：计算等待时间，超时则拒绝（匀速排队）
 */
public class DemoWeek9FlowSlot {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 9 Demo 3: FlowSlot 判断逻辑 ===\n");

        demo1FastFail();
        Thread.sleep(2000);

        demo2WarmUp();
        Thread.sleep(2000);

        demo3RateLimiter();
    }

    /**
     * 演示1：快速失败（CONTROL_BEHAVIOR_DEFAULT）
     * 超过阈值立即拒绝，无等待
     */
    private static void demo1FastFail() throws InterruptedException {
        System.out.println("【演示1】快速失败（controlBehavior=0）");
        System.out.println("规则：QPS=3，超出立即拒绝");
        System.out.println("─".repeat(50));

        FlowRule rule = new FlowRule("fastFailDemo");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(3);
        rule.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_DEFAULT);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        // 同一秒内发 6 个请求
        for (int i = 1; i <= 6; i++) {
            long start = System.currentTimeMillis();
            Entry entry = null;
            try {
                entry = SphU.entry("fastFailDemo");
                System.out.printf("  [%d] ✓ 通过  耗时=%dms%n", i, System.currentTimeMillis() - start);
            } catch (BlockException e) {
                System.out.printf("  [%d] ✗ 拒绝  耗时=%dms（立即返回，无等待）%n",
                        i, System.currentTimeMillis() - start);
            } finally {
                if (entry != null) entry.exit();
            }
        }
        System.out.println("结论：超出 QPS=3 的请求立即被拒绝，耗时接近 0ms\n");
    }

    /**
     * 演示2：Warm Up 预热（CONTROL_BEHAVIOR_WARM_UP）
     * 冷启动时阈值从 count/3 开始，经过 warmUpPeriodSec 秒逐渐升到 count
     */
    private static void demo2WarmUp() throws InterruptedException {
        System.out.println("【演示2】Warm Up 预热（controlBehavior=1）");
        System.out.println("规则：QPS=9，预热时间=3s，冷启动阈值=9/3=3");
        System.out.println("─".repeat(50));

        FlowRule rule = new FlowRule("warmUpDemo");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(9);
        rule.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_WARM_UP);
        rule.setWarmUpPeriodSec(3);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        // 每秒发 9 个请求，观察预热过程中通过数量的变化
        for (int sec = 1; sec <= 4; sec++) {
            int pass = 0, block = 0;
            for (int i = 0; i < 9; i++) {
                Entry entry = null;
                try {
                    entry = SphU.entry("warmUpDemo");
                    pass++;
                } catch (BlockException e) {
                    block++;
                } finally {
                    if (entry != null) entry.exit();
                }
            }
            System.out.printf("  第 %d 秒：通过=%d，拒绝=%d（预热中，阈值逐渐升高）%n", sec, pass, block);
            Thread.sleep(1000);
        }
        System.out.println("结论：第 1 秒只放 ~3 个，随着预热完成逐渐放到 9 个\n");
    }

    /**
     * 演示3：匀速排队（CONTROL_BEHAVIOR_RATE_LIMITER）
     * 请求排队等待，超过 maxQueueingTimeMs 才拒绝
     * 适合削峰填谷场景
     */
    private static void demo3RateLimiter() throws InterruptedException {
        System.out.println("【演示3】匀速排队（controlBehavior=2）");
        System.out.println("规则：QPS=2，最大等待=2000ms");
        System.out.println("效果：每 500ms 放一个请求，超过 2000ms 等待则拒绝");
        System.out.println("─".repeat(50));

        FlowRule rule = new FlowRule("rateLimiterDemo");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(2);
        rule.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER);
        rule.setMaxQueueingTimeMs(2000);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        // 瞬间发 6 个请求，观察排队效果
        long batchStart = System.currentTimeMillis();
        for (int i = 1; i <= 6; i++) {
            long start = System.currentTimeMillis();
            Entry entry = null;
            try {
                entry = SphU.entry("rateLimiterDemo");
                System.out.printf("  [%d] ✓ 通过  等待=%dms（排队后放行）%n",
                        i, System.currentTimeMillis() - start);
            } catch (BlockException e) {
                System.out.printf("  [%d] ✗ 拒绝  等待=%dms（超过 2000ms 上限）%n",
                        i, System.currentTimeMillis() - start);
            } finally {
                if (entry != null) entry.exit();
            }
        }
        System.out.printf("总耗时：%dms%n", System.currentTimeMillis() - batchStart);
        System.out.println("结论：请求被匀速放行（每 500ms 一个），超时的请求被拒绝\n");
    }
}
