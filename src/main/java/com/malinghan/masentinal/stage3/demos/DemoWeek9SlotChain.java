package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;

import java.util.Collections;

/**
 * Week 9 Demo 1: Slot Chain 执行流程可观测
 *
 * 目标：通过自定义 Slot（RequestLoggingSlot）观察每个请求穿过 Slot Chain 的过程
 *
 * 前提：RequestLoggingSlot 已通过 SPI 注册
 * 文件：resources/META-INF/services/com.alibaba.csp.sentinel.slotchain.ProcessorSlot
 *
 * Slot Chain 执行顺序（order 值越小越先执行）：
 *   NodeSelectorSlot   (-10000) → 构建调用树
 *   ClusterBuilderSlot (-9000)  → 归集统计节点
 *   StatisticSlot      (-7000)  → 滑动窗口计数
 *   [RequestLoggingSlot(-6500)] → 自定义：打印请求日志
 *   AuthoritySlot      (-6000)  → 授权规则检查
 *   SystemSlot         (-5000)  → 系统保护检查
 *   [MetricsReportSlot (-3000)] → 自定义：指标上报
 *   FlowSlot           (-2000)  → 流控规则检查
 *   DegradeSlot        (-1000)  → 熔断规则检查
 */
public class DemoWeek9SlotChain {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 9 Demo 1: Slot Chain 执行流程 ===\n");

        // 配置流控规则：QPS=3
        FlowRule rule = new FlowRule("slotChainDemo");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(3);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("规则已加载：slotChainDemo QPS=3");
        System.out.println("观察每个请求穿过 Slot Chain 的日志输出\n");
        System.out.println("─".repeat(60));

        // 发送 5 个请求：前 3 个通过，后 2 个被限流
        for (int i = 1; i <= 5; i++) {
            System.out.printf("%n[主线程] 发送第 %d 个请求%n", i);
            Entry entry = null;
            try {
                entry = SphU.entry("slotChainDemo");
                System.out.println("[主线程] ✓ 业务逻辑执行");
            } catch (BlockException e) {
                System.out.println("[主线程] ✗ 请求被限流: " + e.getClass().getSimpleName());
            } finally {
                if (entry != null) entry.exit();
            }
            System.out.println("─".repeat(60));
        }

        System.out.println("\n观察要点：");
        System.out.println("1. 每个请求都会打印 [RequestLoggingSlot] 进入日志");
        System.out.println("2. 被限流的请求，[RequestLoggingSlot] 会捕获到 FlowException");
        System.out.println("3. 正常请求会打印退出日志，被限流的请求不会打印退出日志");
    }
}
