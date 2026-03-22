package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.context.Context;
import com.alibaba.csp.sentinel.node.DefaultNode;
import com.alibaba.csp.sentinel.slotchain.AbstractLinkedProcessorSlot;
import com.alibaba.csp.sentinel.slotchain.ResourceWrapper;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.spi.Spi;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 自定义 Slot 2：指标上报
 *
 * order = -3000，插在 SystemSlot(-5000) 之后、FlowSlot(-2000) 之前
 * 作用：统计每个资源的 pass/block 数量，模拟上报到监控系统（如 Prometheus）
 */
@Spi(order = -3000)
public class MetricsReportSlot extends AbstractLinkedProcessorSlot<DefaultNode> {

    // 模拟内存中的指标存储（生产中应上报到 Prometheus/InfluxDB 等）
    private static final Map<String, LongAdder> PASS_COUNTER = new ConcurrentHashMap<>();
    private static final Map<String, LongAdder> BLOCK_COUNTER = new ConcurrentHashMap<>();

    @Override
    public void entry(Context context, ResourceWrapper resourceWrapper,
                      DefaultNode node, int count, boolean prioritized, Object... args)
            throws Throwable {
        try {
            fireEntry(context, resourceWrapper, node, count, prioritized, args);
            // 通过：计入 pass
            PASS_COUNTER.computeIfAbsent(resourceWrapper.getName(), k -> new LongAdder()).add(count);
        } catch (BlockException e) {
            // 被拒绝：计入 block
            BLOCK_COUNTER.computeIfAbsent(resourceWrapper.getName(), k -> new LongAdder()).add(count);
            throw e;
        }
    }

    @Override
    public void exit(Context context, ResourceWrapper resourceWrapper, int count, Object... args) {
        fireExit(context, resourceWrapper, count, args);
    }

    /** 打印当前累计指标（供 Demo 调用） */
    public static void printMetrics() {
        System.out.println("\n[MetricsReportSlot] 累计指标：");
        System.out.printf("  %-25s %8s %8s %8s%n", "resource", "pass", "block", "total");
        System.out.println("  " + "─".repeat(55));

        // 合并所有资源名
        java.util.Set<String> resources = new java.util.HashSet<>();
        resources.addAll(PASS_COUNTER.keySet());
        resources.addAll(BLOCK_COUNTER.keySet());

        for (String resource : resources) {
            long pass  = PASS_COUNTER.getOrDefault(resource, new LongAdder()).sum();
            long block = BLOCK_COUNTER.getOrDefault(resource, new LongAdder()).sum();
            System.out.printf("  %-25s %8d %8d %8d%n", resource, pass, block, pass + block);
        }
    }
}
