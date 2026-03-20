// 文件名：demo_week6_2.java
// 运行方式：作为 Spring Boot 组件使用，演示统一 BlockExceptionHandler 和 UrlCleaner
// 说明：Spring Cloud Alibaba Sentinel 集成的关键组件示例

import com.alibaba.csp.sentinel.adapter.spring.webmvc.callback.BlockExceptionHandler;
import com.alibaba.csp.sentinel.adapter.spring.webmvc.callback.UrlCleaner;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowException;
import com.alibaba.csp.sentinel.slots.system.SystemBlockException;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

// ============================================================
// 组件1：统一限流/熔断异常处理器
// 所有被 Sentinel 拦截的 HTTP 请求都会走这里
// ============================================================
@Component
class GlobalBlockExceptionHandler implements BlockExceptionHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       BlockException e) throws Exception {
        // 设置响应格式
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(429);

        // 根据异常类型返回不同的提示信息
        String msg;
        String code;
        if (e instanceof FlowException) {
            // 流控触发（QPS 或线程数超限）
            code = "FLOW_LIMIT";
            msg = "请求过于频繁，请稍后重试";
        } else if (e instanceof DegradeException) {
            // 熔断触发（慢调用/异常比例过高）
            code = "CIRCUIT_OPEN";
            msg = "服务暂时不可用，请稍后重试";
        } else if (e instanceof ParamFlowException) {
            // 热点参数限流触发
            code = "PARAM_FLOW_LIMIT";
            msg = "当前请求参数访问过于频繁";
        } else if (e instanceof SystemBlockException) {
            // 系统保护触发（CPU/Load 过高）
            code = "SYSTEM_PROTECT";
            msg = "系统繁忙，请稍后重试";
        } else if (e instanceof AuthorityException) {
            // 授权规则触发（黑白名单）
            response.setStatus(403);
            code = "AUTHORITY_DENY";
            msg = "无访问权限";
        } else {
            code = "BLOCKED";
            msg = "服务限流";
        }

        // 返回标准 JSON 响应
        String json = String.format(
            "{\"success\":false,\"code\":\"%s\",\"message\":\"%s\"}",
            code, msg
        );
        response.getWriter().write(json);
    }
}

// ============================================================
// 组件2：URL 清洗器
// 将路径参数合并，避免每个 ID 都成为独立资源
// 例如：/api/product/123 → /api/product/{id}
// ============================================================
@Component
class MyUrlCleaner implements UrlCleaner {

    @Override
    public String clean(String originUrl) {
        if (originUrl == null) {
            return originUrl;
        }
        // 将纯数字路径段替换为 {id}
        // /api/product/123        → /api/product/{id}
        // /api/order/456/items    → /api/order/{id}/items
        return originUrl.replaceAll("/\\d+", "/{id}");
    }
}
