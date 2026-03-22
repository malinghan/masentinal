package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.node.ClusterNode;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.clusterbuilder.ClusterBuilderSlot;

import java.util.Arrays;
import java.util.Collections;

/**
 * Week 9 Demo 4: 生产问题排查工具
 *
 * 覆盖 week9 知识点4：生产环境最佳实践与常见问题排查
 *
 * 演示 6 个最常见的生产问题及排查方法：
 *   1. 规则不生效（资源名不匹配）
 *   2. 热点规则不生效（未传参数）
 *   3. 链路模式不生效（web-context-unify 未关闭）
 *   4. 重启后规则丢失（未持久化）
 *   5. Dashboard 看不到应用（无流量触发）
 *   6. 熔断后不恢复（timeWindow 配置问题）
 */
public class DemoWeek9Troubleshoot {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 9 Demo 4: 生产问题排查 ===\n");

        problem1ResourceNameMismatch();
        Thread.sleep(1000);

        problem2HotParamMissing();
        Thread.sleep(1000);

        problem3RulesDiagnosis();
        Thread.sleep(1000);

        problem4CircuitBreakerNotRecover();
    }

    /**
     * 问题1：规则不生效 —— 资源名不匹配
     *
     * 现象：配置了规则，但请求从不被限流
     * 原因：代码中的资源名和规则中的资源名不一致
     */
    private static void problem1ResourceNameMismatch() {
        System.out.println("【问题1】规则不生效 —— 资源名不匹配");
        System.out.println("─".repeat(50));

        // 规则配置的资源名
        String ruleResource = "queryOrder";
        // 代码中实际使用的资源名（多了空格，常见手误）
        String codeResource = "queryOrder ";

        FlowRule rule = new FlowRule(ruleResource);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(1);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("规则资源名: \"" + ruleResource + "\"");
        System.out.println("代码资源名: \"" + codeResource + "\" （注意末尾有空格）");
        System.out.println();

        // 用错误的资源名发请求，规则不会生效
        for (int i = 0; i < 3; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry(codeResource);
                System.out.println("  [错误资源名] 请求通过（规则未命中，永远不会限流）");
            } catch (BlockException e) {
                System.out.println("  [错误资源名] 被限流");
            } finally {
                if (entry != null) entry.exit();
            }
        }

        System.out.println();
        System.out.println("排查方法：");
        System.out.println("  // 打印当前资源的规则，如果为空说明资源名不匹配");
        System.out.println("  List<FlowRule> rules = FlowRuleManager.getRules();");
        System.out.println("  rules.forEach(r -> System.out.println(r.getResource()));");
        System.out.println();

        // 正确做法：打印所有规则，对比资源名
        System.out.println("当前所有流控规则：");
        FlowRuleManager.getRules().forEach(r ->
                System.out.println("  resource=\"" + r.getResource() + "\" count=" + r.getCount()));

        System.out.println("\n修复：统一使用常量定义资源名，避免手写字符串");
        System.out.println("  public static final String RESOURCE_QUERY_ORDER = \"queryOrder\";");
        System.out.println();
    }

    /**
     * 问题2：热点规则不生效 —— 未传参数值
     *
     * 现象：配置了热点参数规则，但请求从不被限流
     * 原因：SphU.entry() 没有传第 4 个参数（参数值）
     */
    private static void problem2HotParamMissing() {
        System.out.println("【问题2】热点规则不生效 —— 未传参数值");
        System.out.println("─".repeat(50));

        System.out.println("错误写法：SphU.entry(\"resource\")  ← 没有传参数");
        System.out.println("正确写法：SphU.entry(\"resource\", EntryType.IN, 1, productId)");
        System.out.println();
        System.out.println("热点规则要求第 4 个参数必须传入，否则无法匹配参数索引");
        System.out.println("参考 DemoWeek4 中的正确用法：");
        System.out.println("  entry = SphU.entry(RESOURCE_NAME, EntryType.IN, 1, productId);");
        System.out.println();
    }

    /**
     * 问题3：规则诊断工具
     *
     * 打印当前所有规则和资源统计，帮助快速定位问题
     */
    private static void problem3RulesDiagnosis() throws InterruptedException {
        System.out.println("【问题3】规则诊断工具 —— 打印当前规则和资源统计");
        System.out.println("─".repeat(50));

        // 先制造一些流量
        FlowRule rule = new FlowRule("diagnosisDemo");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(3);
        FlowRuleManager.loadRules(Arrays.asList(rule));

        for (int i = 0; i < 8; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry("diagnosisDemo");
            } catch (BlockException ignored) {
            } finally {
                if (entry != null) entry.exit();
            }
        }

        // 诊断输出
        System.out.println("\n=== Sentinel 规则诊断报告 ===");

        System.out.println("\n[流控规则]");
        System.out.printf("  %-25s %8s %8s %10s %12s%n", "resource", "grade", "count", "strategy", "behavior");
        System.out.println("  " + "─".repeat(70));
        FlowRuleManager.getRules().forEach(r -> {
            String grade    = r.getGrade() == 0 ? "线程数" : "QPS";
            String strategy = new String[]{"直接", "关联", "链路"}[r.getStrategy()];
            String behavior = new String[]{"快速失败", "WarmUp", "排队"}[r.getControlBehavior()];
            System.out.printf("  %-25s %8s %8.0f %10s %12s%n",
                    r.getResource(), grade, r.getCount(), strategy, behavior);
        });

        System.out.println("\n[熔断规则]");
        if (DegradeRuleManager.getRules().isEmpty()) {
            System.out.println("  （无熔断规则）");
        } else {
            DegradeRuleManager.getRules().forEach(r ->
                    System.out.printf("  resource=%-20s grade=%d count=%.1f timeWindow=%d%n",
                            r.getResource(), r.getGrade(), r.getCount(), r.getTimeWindow()));
        }

        System.out.println("\n[资源统计]");
        System.out.printf("  %-25s %10s %10s %8s%n", "resource", "passQps", "blockQps", "avgRt");
        System.out.println("  " + "─".repeat(60));
        ClusterNode cn = ClusterBuilderSlot.getClusterNode("diagnosisDemo");
        if (cn != null) {
            System.out.printf("  %-25s %10.1f %10.1f %8.1f%n",
                    "diagnosisDemo", cn.passQps(), cn.blockQps(), cn.avgRt());
        }
        System.out.println();
    }

    /**
     * 问题4：熔断后不恢复 —— timeWindow 理解错误
     *
     * 现象：熔断触发后，等了很久还是 OPEN 状态
     * 原因：timeWindow 单位是秒，设置过大
     */
    private static void problem4CircuitBreakerNotRecover() throws InterruptedException {
        System.out.println("【问题4】熔断后不恢复 —— timeWindow 配置说明");
        System.out.println("─".repeat(50));

        System.out.println("错误配置：timeWindow=60000  ← 误以为是毫秒，实际是 60000 秒（约 16 小时）");
        System.out.println("正确配置：timeWindow=10     ← 10 秒后进入 HALF_OPEN 探测");
        System.out.println();

        // 演示正确配置：timeWindow=3 秒
        DegradeRule rule = new DegradeRule("circuitDemo");
        rule.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);
        rule.setCount(0.5);          // 异常比例 50%
        rule.setMinRequestAmount(3);
        rule.setTimeWindow(3);       // 熔断 3 秒后进入 HALF_OPEN
        rule.setStatIntervalMs(1000);
        DegradeRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("演示：timeWindow=3s 的熔断恢复过程");
        System.out.println();

        // 触发熔断：发送异常请求
        System.out.println("步骤1：触发熔断（发送异常请求）");
        for (int i = 0; i < 5; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry("circuitDemo");
                // 模拟异常
                com.alibaba.csp.sentinel.Tracer.trace(new RuntimeException("模拟异常"));
            } catch (BlockException e) {
                System.out.println("  已熔断: " + e.getClass().getSimpleName());
            } finally {
                if (entry != null) entry.exit();
            }
        }

        // 验证熔断状态
        System.out.println("\n步骤2：验证熔断状态（请求应全部被拒绝）");
        for (int i = 0; i < 3; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry("circuitDemo");
                System.out.println("  请求通过（熔断未触发）");
            } catch (BlockException e) {
                System.out.println("  ✗ 被熔断拒绝: " + e.getClass().getSimpleName());
            } finally {
                if (entry != null) entry.exit();
            }
        }

        // 等待 timeWindow 过后
        System.out.println("\n步骤3：等待 3 秒（timeWindow 结束，进入 HALF_OPEN）...");
        Thread.sleep(3500);

        System.out.println("\n步骤4：发送探测请求（HALF_OPEN 状态，放一个请求进来）");
        Entry entry = null;
        try {
            entry = SphU.entry("circuitDemo");
            System.out.println("  探测请求通过 → 熔断器恢复为 CLOSED");
        } catch (BlockException e) {
            System.out.println("  探测请求被拒绝 → 熔断器回到 OPEN");
        } finally {
            if (entry != null) entry.exit();
        }

        System.out.println("\n熔断状态机：CLOSED → OPEN → (timeWindow) → HALF_OPEN → CLOSED");
        System.out.println();
    }
}
