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
 * 自定义 Slot：请求日志记录
 *
 * 在 FlowSlot（order=-2000）之前执行（order=-3000）
 * 记录每个资源的请求进入和退出，以及是否被限流
 *
 * 注册方式：在 resources/META-INF/services/ 目录下创建文件：
 * 文件名：com.alibaba.csp.sentinel.slotchain.ProcessorSlot
 * 内容：demo_week9_1（或完整包名.demo_week9_1）
 */
@Spi(order = -3000) // 在 FlowSlot(-2000) 之前，SystemSlot(-5000) 之后执行
public class DemoWeek9 extends AbstractLinkedProcessorSlot<DefaultNode>  {


    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    @Override
    public void entry(Context context, ResourceWrapper resourceWrapper,
                      DefaultNode node, int count, boolean prioritized, Object... args)
            throws Throwable {

        String time = LocalDateTime.now().format(FORMATTER);
        String resource = resourceWrapper.getName();
        String origin = context.getOrigin();
        EntryType type = resourceWrapper.getEntryType();

        System.out.printf("[%s] [CustomSlot] 请求进入 | 资源=%s | 来源=%s | 类型=%s%n",
                time, resource, origin.isEmpty() ? "unknown" : origin, type);

        try {
            // 必须调用 fireEntry，将控制权传递给下一个 Slot
            // 如果不调用，后续的 FlowSlot、DegradeSlot 等都不会执行
            fireEntry(context, resourceWrapper, node, count, prioritized, args);

            // fireEntry 正常返回，说明所有后续 Slot 都通过了（请求被放行）
            System.out.printf("[%s] [CustomSlot] 请求放行 | 资源=%s%n", time, resource);

        } catch (Throwable e) {
            // fireEntry 抛出异常，说明某个后续 Slot 拒绝了请求
            System.out.printf("[%s] [CustomSlot] 请求被拒绝 | 资源=%s | 原因=%s%n",
                    time, resource, e.getClass().getSimpleName());
            // 必须重新抛出，否则限流/熔断不会生效
            throw e;
        }
    }

    @Override
    public void exit(Context context, ResourceWrapper resourceWrapper,
                     int count, Object... args) {

        String time = LocalDateTime.now().format(FORMATTER);
        String resource = resourceWrapper.getName();

        // 可以在这里记录响应时间、统计数据等
        System.out.printf("[%s] [CustomSlot] 请求退出 | 资源=%s%n", time, resource);

        // 必须调用 fireExit，将退出事件传递给下一个 Slot
        fireExit(context, resourceWrapper, count, args);
    }
}
