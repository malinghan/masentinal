package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.context.Context;
import com.alibaba.csp.sentinel.node.DefaultNode;
import com.alibaba.csp.sentinel.slotchain.AbstractLinkedProcessorSlot;
import com.alibaba.csp.sentinel.slotchain.ResourceWrapper;
import com.alibaba.csp.sentinel.spi.Spi;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 自定义 Slot 1：请求日志记录
 *
 * order = -6500，插在 StatisticSlot(-7000) 之后、AuthoritySlot(-6000) 之前
 * 作用：打印每个请求进入/退出/被拒绝的日志，让 Slot Chain 执行过程可见
 */
@Spi(order = -6500)
public class RequestLoggingSlot extends AbstractLinkedProcessorSlot<DefaultNode> {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    @Override
    public void entry(Context context, ResourceWrapper resourceWrapper,
                      DefaultNode node, int count, boolean prioritized, Object... args)
            throws Throwable {

        String time = LocalDateTime.now().format(FMT);
        String resource = resourceWrapper.getName();
        String origin = context.getOrigin().isEmpty() ? "default" : context.getOrigin();
        EntryType type = resourceWrapper.getEntryType();

        System.out.printf("[%s] [RequestLoggingSlot] → 进入 | resource=%-20s origin=%s type=%s%n",
                time, resource, origin, type);

        try {
            fireEntry(context, resourceWrapper, node, count, prioritized, args);
            // fireEntry 正常返回 = 后续所有 Slot 都通过了
            System.out.printf("[%s] [RequestLoggingSlot] ✓ 放行 | resource=%s%n", time, resource);
        } catch (Throwable e) {
            // 某个后续 Slot 抛出了 BlockException
            System.out.printf("[%s] [RequestLoggingSlot] ✗ 拒绝 | resource=%-20s reason=%s%n",
                    time, resource, e.getClass().getSimpleName());
            throw e; // 必须重新抛出，否则限流不生效
        }
    }

    @Override
    public void exit(Context context, ResourceWrapper resourceWrapper, int count, Object... args) {
        String time = LocalDateTime.now().format(FMT);
        System.out.printf("[%s] [RequestLoggingSlot] ← 退出 | resource=%s%n",
                time, resourceWrapper.getName());
        fireExit(context, resourceWrapper, count, args);
    }
}
