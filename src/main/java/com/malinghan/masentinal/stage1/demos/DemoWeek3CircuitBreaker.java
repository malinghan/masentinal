package com.malinghan.masentinal.stage1.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class DemoWeek3CircuitBreaker {

    public static final String RESOURCE_NAME = "slowServicePayment";

    private static void initDegradeRules() {
       List<DegradeRule> rules = new ArrayList<>();
       DegradeRule rule = new DegradeRule(RESOURCE_NAME);
       rule.setGrade(CircuitBreakerStrategy.SLOW_REQUEST_RATIO.getType());
       // 熔断策略：慢调用比例
       rule.setGrade(CircuitBreakerStrategy.SLOW_REQUEST_RATIO.getType());
       rule.setCount(200); // 最大允许响应时间：超过 200ms 算慢调用
       rule.setSlowRatioThreshold(0.5);  // 慢调用比例阈值：超过 50% 触发熔断
       rule.setMinRequestAmount(5);  // 至少 5 个请求才开始统计
       rule.setStatIntervalMs(1000); // 统计窗口：1 秒. 每秒统计
       rule.setTimeWindow(5); // 熔断持续时间：5 秒后进入 HALF_OPEN

        rules.add(rule);
        DegradeRuleManager.loadRules(rules);
        System.out.println("熔断规则加载：慢调用(>200ms)比例超过50%触发熔断，持续5秒");
    }

    public static void main(String[] args) {
        initDegradeRules();
        System.out.println("=== 阶段1：1. 正常请求（前5个，建立基线）===");
        sendRequests(5, false);

        System.out.println("\n=== 阶段2：2. 模拟慢请求（触发熔断）===");
        sendRequests(10, true); // 熔断间隔

        System.out.println("\n=== 阶段3：3. 熔断中，所有请求被拒绝 ===");
        sendRequests(3, false); //此时熔断器 OPEN，直接拒绝

        System.out.println("\n=== 阶段4：4. 熔断中，熔断器进入 HALF_OPEN 状态，尝试恢复熔断 ===");
        sendRequests(3, false); //半开探测时，尝试恢复熔断

        System.out.println("\n=== 阶段5：5. 熔断器进入 HALF_OPEN 状态，尝试恢复熔断 ===");
        sendRequests(3, false); // 熔断恢复
    }

    /**
     * 发送请求
     * @param count 请求数量
     * @param slow 是否模拟慢请求
     */
    private static void sendRequests(int count, boolean slow)  {
        for (int i = 0; i < count; i++) {
            try (Entry entry = SphU.entry(RESOURCE_NAME)) {
                if (slow) {
                    // 模拟慢调用：随机 300-500ms
                    int delay = 300 + ThreadLocalRandom.current().nextInt(200);
                    Thread.sleep(delay);
                    System.out.println("  请求 #" + i + " 慢调用完成（" + delay + "ms）");
                } else {
                    // 正常请求：50ms 以内
                    Thread.sleep(50);
                    System.out.println("  请求 #" + i + " 正常完成（50ms）");
                }
            } catch (BlockException | InterruptedException e) {
                System.out.println("  请求 #" + i + " 被熔断拒绝！[" + e.getClass().getSimpleName() + "]");
            }
        }
    }
}
