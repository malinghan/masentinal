package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.context.Context;
import com.alibaba.csp.sentinel.node.DefaultNode;
import com.alibaba.csp.sentinel.slotchain.AbstractLinkedProcessorSlot;
import com.alibaba.csp.sentinel.slotchain.ResourceWrapper;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import com.alibaba.csp.sentinel.spi.Spi;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 自定义 Slot 3：差异化限流
 *
 * order = -2500，插在 SystemSlot(-5000) 之后、FlowSlot(-2000) 之前
 * 根据 context.getOrigin() 判断用户等级，实施差异化 QPS 限制
 */
@Spi(order = -2500)
public class UserGradeSlot extends AbstractLinkedProcessorSlot<DefaultNode> {

    private static final Map<String, Integer> GRADE_LIMIT = Map.of(
            "vip",     10,
            "normal",   3,
            "unknown",  1
    );

    private static final Map<String, LongAdder> COUNTERS = new ConcurrentHashMap<>();
    private static volatile long currentSecond = System.currentTimeMillis() / 1000;

    @Override
    public void entry(Context context, ResourceWrapper resourceWrapper,
                      DefaultNode node, int count, boolean prioritized, Object... args)
            throws Throwable {

        String origin = context.getOrigin();
        if (origin == null || origin.isEmpty()) origin = "unknown";

        long nowSecond = System.currentTimeMillis() / 1000;
        if (nowSecond > currentSecond) {
            currentSecond = nowSecond;
            COUNTERS.clear();
        }

        int limit = GRADE_LIMIT.getOrDefault(origin, 1);
        LongAdder counter = COUNTERS.computeIfAbsent(origin, k -> new LongAdder());

        if (counter.sum() >= limit) {
            throw new FlowException(origin);
        }

        counter.increment();
        fireEntry(context, resourceWrapper, node, count, prioritized, args);
    }

    @Override
    public void exit(Context context, ResourceWrapper resourceWrapper, int count, Object... args) {
        fireExit(context, resourceWrapper, count, args);
    }
}
