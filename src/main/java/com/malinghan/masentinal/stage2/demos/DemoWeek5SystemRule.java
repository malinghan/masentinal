package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;

import java.util.Collections;

/**
 * Week 5 Demo 1: 系统自适应保护
 *
 * 演示五个系统保护维度：
 *   - CPU 使用率
 *   - 系统负载（Load，仅 Linux）
 *   - 平均 RT
 *   - 最大并发线程数
 *   - 入口总 QPS
 *
 * 运行说明：
 *   系统保护规则在当前机器指标超过阈值时触发，
 *   本 Demo 打印当前系统指标，方便对照规则配置。
 */
public class DemoWeek5SystemRule {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 5 Demo 1: 系统自适应保护 ===\n");

        // 打印当前系统指标
        printCurrentMetrics();

        // 演示1：CPU 使用率保护
        demo1CpuUsage();

        // 演示2：完整的五维度规则配置
        demo2FullSystemRule();
    }

    /**
     * 演示1：CPU 使用率保护
     * 当 CPU > 阈值时，Sentinel 自动拒绝新请求
     */
    private static void demo1CpuUsage() {
        System.out.println("【演示1】CPU 使用率保护");
        System.out.println("─".repeat(50));

        SystemRule rule = new SystemRule();
        rule.setHighestCpuUsage(0.8); // CPU > 80% 触发保护
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        double currentCpu = SystemRuleManager.getCurrentCpuUsage();
        System.out.printf("当前 CPU 使用率: %.2f%n", currentCpu);
        System.out.printf("保护阈值:        %.2f%n", 0.8);
        System.out.printf("当前状态:        %s%n",
                currentCpu > 0.8 ? "⚠ 触发保护" : "✓ 正常");
        System.out.println();
    }

    /**
     * 演示2：五个维度的完整配置
     */
    private static void demo2FullSystemRule() {
        System.out.println("【演示2】五维度系统保护规则");
        System.out.println("─".repeat(50));

        SystemRule rule = new SystemRule();
        rule.setHighestCpuUsage(0.8);      // CPU 使用率 > 80%
        rule.setHighestSystemLoad(3.0);    // 系统 Load > 3.0（仅 Linux）
        rule.setAvgRt(500);                // 平均 RT > 500ms
        rule.setMaxThread(200);            // 并发线程数 > 200
        rule.setQps(1000);                 // 入口总 QPS > 1000
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("规则配置：");
        System.out.printf("  CPU 使用率阈值:    %.1f%%%n", 0.8 * 100);
        System.out.printf("  系统 Load 阈值:    %.1f（仅 Linux）%n", 3.0);
        System.out.printf("  平均 RT 阈值:      %dms%n", 500);
        System.out.printf("  最大并发线程数:    %d%n", 200);
        System.out.printf("  入口总 QPS 阈值:   %d%n", 1000);

        System.out.println("\n当前系统指标：");
        printCurrentMetrics();

        System.out.println("说明：");
        System.out.println("  任意一个维度超过阈值，Sentinel 就会拒绝新的入口请求");
        System.out.println("  系统保护是最后一道防线，保护整机不被打垮");
        System.out.println("  BBR 算法：在系统负载接近极限时，自动收紧入口流量");
    }

    private static void printCurrentMetrics() {
        System.out.println("当前系统指标：");
        System.out.printf("  CPU 使用率:    %.4f%n", SystemRuleManager.getCurrentCpuUsage());
        System.out.printf("  系统 Load:     %.4f%n", SystemRuleManager.getCurrentSystemAvgLoad());
        System.out.printf("  RT 阈值:       %.1f%n",  SystemRuleManager.getRtThreshold());
        System.out.printf("  最大线程数:    %d%n",    SystemRuleManager.getMaxThreadThreshold());
        System.out.printf("  系统保护状态:  %s%n",    SystemRuleManager.getCheckSystemStatus() ? "保护中" : "正常");
        System.out.println();
    }
}
