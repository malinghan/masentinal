package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;

import java.util.Arrays;

/**
 * Week 9 Demo 5: 自定义 Slot —— 差异化限流
 *
 * 目标：演示如何通过自定义 Slot 实现内置规则无法做到的业务逻辑
 *
 * 场景：根据用户等级差异化限流
 *   - VIP 用户：QPS=10
 *   - 普通用户：QPS=3
 *   - 未知用户：QPS=1
 *
 * 实现方式：
 *   在 FlowSlot 之前插入 UserGradeSlot，读取 context.getOrigin()
 *   作为用户等级标识，动态决定是否放行
 */
public class DemoWeek9CustomSlot {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 9 Demo 5: 自定义 Slot —— 差异化限流 ===\n");

        // 配置基础流控规则（兜底）
        FlowRule baseRule = new FlowRule("userGradeDemo");
        baseRule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        baseRule.setCount(100); // 基础规则设高一点，让 UserGradeSlot 先拦截
        FlowRuleManager.loadRules(Arrays.asList(baseRule));

        System.out.println("差异化限流规则（由 UserGradeSlot 实现）：");
        System.out.println("  VIP 用户：QPS=10");
        System.out.println("  普通用户：QPS=3");
        System.out.println("  未知用户：QPS=1");
        System.out.println();

        // 模拟不同等级用户的请求
        System.out.println("【测试 VIP 用户】发送 5 个请求（阈值=10，应全部通过）");
        sendRequestsWithOrigin("userGradeDemo", "vip", 5);

        System.out.println("\n【测试普通用户】发送 5 个请求（阈值=3，应通过 3 个）");
        sendRequestsWithOrigin("userGradeDemo", "normal", 5);

        System.out.println("\n【测试未知用户】发送 5 个请求（阈值=1，应通过 1 个）");
        sendRequestsWithOrigin("userGradeDemo", "unknown", 5);

        System.out.println();
        MetricsReportSlot.printMetrics();

        System.out.println("\n关键代码（UserGradeSlot）：");
        System.out.println("  String origin = context.getOrigin(); // 读取来源（用户等级）");
        System.out.println("  int limit = getLimit(origin);        // 根据等级获取阈值");
        System.out.println("  if (counter.get(origin) >= limit) throw new FlowException(...);");
    }

    private static void sendRequestsWithOrigin(String resource, String origin, int count) {
        int pass = 0, block = 0;
        for (int i = 0; i < count; i++) {
            // 通过 ContextUtil.enter 设置来源（用户等级）
            com.alibaba.csp.sentinel.context.ContextUtil.enter(resource, origin);
            Entry entry = null;
            try {
                entry = SphU.entry(resource, EntryType.IN);
                pass++;
                System.out.printf("  [%s][%d] ✓ 通过%n", origin, i + 1);
            } catch (BlockException e) {
                block++;
                System.out.printf("  [%s][%d] ✗ 限流%n", origin, i + 1);
            } finally {
                if (entry != null) entry.exit();
                com.alibaba.csp.sentinel.context.ContextUtil.exit();
            }
        }
        System.out.printf("  统计：通过=%d，限流=%d%n", pass, block);
    }
}

