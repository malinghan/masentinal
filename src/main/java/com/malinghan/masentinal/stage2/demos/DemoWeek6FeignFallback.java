package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Week 6 Demo 3: Feign + Sentinel 熔断配置
 *
 * 演示两种 Fallback 方式：
 *   1. fallback：简单降级，不感知异常原因
 *   2. fallbackFactory：可以拿到具体异常，区分限流/熔断/网络错误
 *
 * 前提配置（application.yml）：
 *   feign:
 *     sentinel:
 *       enabled: true
 *
 * 关键区别：
 *   fallback        → 适合所有异常统一返回默认值的场景
 *   fallbackFactory → 适合需要区分异常类型、记录日志的场景
 *   两者不能同时配置，只能选一个
 */

// ── 方式1：fallback（简单降级）──────────────────────────────────────
@FeignClient(
    name = "product-service",
    fallback = DemoWeek6FeignFallback.ProductClientFallback.class
)
interface ProductClient {

    @GetMapping("/product/{id}")
    String getProduct(@PathVariable("id") Long id);
}

@Component
class ProductClientFallback implements ProductClient {
    @Override
    public String getProduct(Long id) {
        // 不感知异常原因，统一返回默认值
        return "{\"id\":" + id + ",\"name\":\"默认商品\",\"msg\":\"服务暂不可用\"}";
    }
}


// ── 方式2：fallbackFactory（感知异常原因）──────────────────────────
@FeignClient(
    name = "order-service",
    fallbackFactory = DemoWeek6FeignFallback.OrderClientFallbackFactory.class
)
interface OrderClient {

    @GetMapping("/order/{id}")
    String getOrder(@PathVariable("id") Long id);
}

@Component
class OrderClientFallbackFactory implements FallbackFactory<OrderClient> {

    @Override
    public OrderClient create(Throwable cause) {
        return id -> {
            // 区分异常类型，返回不同的降级响应
            if (cause instanceof FlowException) {
                return "{\"code\":\"FLOW_LIMIT\",\"msg\":\"订单服务限流，请稍后重试\"}";
            }
            if (cause instanceof BlockException) {
                return "{\"code\":\"CIRCUIT_OPEN\",\"msg\":\"订单服务熔断，请稍后重试\"}";
            }
            // 网络异常、超时等
            return "{\"code\":\"SERVICE_ERROR\",\"msg\":\"订单服务异常: " + cause.getMessage() + "\"}";
        };
    }
}


// ── Demo 入口（说明类，非 Spring Bean）──────────────────────────────
public class DemoWeek6FeignFallback {

    // 暴露内部类供 @FeignClient 引用
    public static class ProductClientFallback extends
            com.malinghan.masentinal.stage2.demos.ProductClientFallback {}

    public static class OrderClientFallbackFactory extends
            com.malinghan.masentinal.stage2.demos.OrderClientFallbackFactory {}

    /**
     * 运行说明（无法直接 main 运行，需要 Spring Boot 容器）：
     *
     * 1. 启动应用后，访问任意使用 ProductClient / OrderClient 的接口
     * 2. 在 Sentinel Dashboard 对 product-service 或 order-service 配置流控规则
     * 3. 触发限流后，观察 fallback 返回的降级响应
     *
     * 验证 fallback 生效：
     *   curl http://localhost:8081/api/product/1
     *   → 正常：{"id":1,"name":"iPhone 15"}
     *   → 限流：{"id":1,"name":"默认商品","msg":"服务暂不可用"}
     *
     * 验证 fallbackFactory 感知异常：
     *   curl http://localhost:8081/api/order/1
     *   → 限流：{"code":"FLOW_LIMIT","msg":"订单服务限流，请稍后重试"}
     *   → 熔断：{"code":"CIRCUIT_OPEN","msg":"订单服务熔断，请稍后重试"}
     */
    public static void main(String[] args) {
        System.out.println("=== Week 6 Demo 3: Feign + Sentinel 熔断配置 ===\n");
        System.out.println("本 Demo 为 Spring Boot 组件，需要在容器中运行。");
        System.out.println();
        System.out.println("两种 Fallback 方式对比：");
        System.out.println("  fallback        → 统一降级，不感知异常原因");
        System.out.println("  fallbackFactory → 可区分 FlowException / DegradeException / 网络异常");
        System.out.println();
        System.out.println("配置要求（application.yml）：");
        System.out.println("  feign:");
        System.out.println("    sentinel:");
        System.out.println("      enabled: true");
        System.out.println();
        System.out.println("注意：fallback 和 fallbackFactory 不能同时配置，只能选一个。");
    }
}
