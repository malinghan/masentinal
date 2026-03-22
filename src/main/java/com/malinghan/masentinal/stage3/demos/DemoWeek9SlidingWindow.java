package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.node.ClusterNode;
import com.alibaba.csp.sentinel.node.metric.MetricNode;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.clusterbuilder.ClusterBuilderSlot;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Week 9 Demo 2: 滑动窗口统计可视化
 *
 * 目标：直观展示 LeapArray 滑动窗口的统计数据
 *
 * 原理：
 *   Sentinel 默认用 1 秒窗口 / 2 个格子（每格 500ms）统计 QPS
 *   通过 ClusterNode.metrics() 可以读取每个时间格子的统计数据
 *
 * 演示内容：
 *   1. 发送一批请求，触发限流
 *   2. 每隔 500ms 打印一次滑动窗口的统计快照
 *   3. 观察窗口"滑动"时旧数据被清零的过程
 */
public class DemoWeek9SlidingWindow {

    private static final String RESOURCE = "slidingWindowDemo";

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Week 9 Demo 2: 滑动窗口统计可视化 ===\n");

        // 配置规则：QPS=5
        FlowRule rule = new FlowRule(RESOURCE);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(5);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("规则：QPS=5");
        System.out.println("操作：每轮发送 10 个请求，观察滑动窗口统计变化\n");

        // 第一轮：发送 10 个请求（5 通过 5 限流）
        System.out.println("【第一轮】发送 10 个请求");
        sendRequests(10);
        printWindowStats("第一轮结束后");

        // 等待 1 秒，窗口滑过
        System.out.println("\n等待 1 秒（窗口滑动）...");
        Thread.sleep(1000);
        printWindowStats("等待 1 秒后（窗口已滑动）");

        // 第二轮：再发 10 个请求
        System.out.println("\n【第二轮】再发送 10 个请求");
        sendRequests(10);
        printWindowStats("第二轮结束后");

        // 等待 500ms，观察半个窗口的变化
        System.out.println("\n等待 500ms（半个窗口）...");
        Thread.sleep(500);
        printWindowStats("等待 500ms 后");

        System.out.println("\n观察要点：");
        System.out.println("1. passQps + blockQps = 总请求数");
        System.out.println("2. 等待 1 秒后，上一轮的统计数据清零（窗口滑过）");
        System.out.println("3. 每个时间格子只保留最近 500ms 的数据");
    }

    private static void sendRequests(int count) {
        int pass = 0, block = 0;
        for (int i = 0; i < count; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry(RESOURCE);
                pass++;
            } catch (BlockException e) {
                block++;
            } finally {
                if (entry != null) entry.exit();
            }
        }
        System.out.printf("  发送 %d 个请求 → 通过 %d，限流 %d%n", count, pass, block);
    }

    private static void printWindowStats(String label) {
        ClusterNode clusterNode = ClusterBuilderSlot.getClusterNode(RESOURCE);
        if (clusterNode == null) {
            System.out.println("[" + label + "] 暂无统计数据");
            return;
        }

        System.out.println("\n[" + label + "] 滑动窗口统计：");
        System.out.printf("  %-20s %8s %8s %8s %8s%n", "指标", "当前值", "说明", "", "");
        System.out.println("  " + "─".repeat(50));
        System.out.printf("  %-20s %8.1f  (最近 1 秒通过的 QPS)%n",   "passQps",      clusterNode.passQps());
        System.out.printf("  %-20s %8.1f  (最近 1 秒被限流的 QPS)%n", "blockQps",     clusterNode.blockQps());
        System.out.printf("  %-20s %8.1f  (最近 1 秒总 QPS)%n",       "totalQps",     clusterNode.totalQps());
        System.out.printf("  %-20s %8.1f  (最近 1 秒平均 RT ms)%n",   "avgRt",        clusterNode.avgRt());
        System.out.printf("  %-20s %8d  (当前并发线程数)%n",           "curThreadNum", clusterNode.curThreadNum());

        // 打印每个时间格子的详细数据（metrics() 返回 Map<Long时间戳, MetricNode>）
        Map<Long, MetricNode> metricsMap = clusterNode.metrics();
        if (metricsMap != null && !metricsMap.isEmpty()) {
            System.out.println("\n  时间格子明细（最近 4 个格子）：");
            System.out.printf("  %-15s %8s %8s %8s%n", "时间戳(s)", "pass", "block", "rt");
            System.out.println("  " + "─".repeat(45));
            // 按时间戳升序，取最后 4 个
            new TreeMap<>(metricsMap).entrySet().stream()
                    .skip(Math.max(0, metricsMap.size() - 4))
                    .forEach(e -> {
                        MetricNode m = e.getValue();
                        System.out.printf("  %-15d %8d %8d %8d%n",
                                m.getTimestamp(), m.getPassQps(), m.getBlockQps(), m.getRt());
                    });
        }
    }
}
