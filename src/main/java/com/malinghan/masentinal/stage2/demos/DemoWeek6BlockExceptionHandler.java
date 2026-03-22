package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.adapter.spring.webmvc_v6x.callback.BlockExceptionHandler;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowException;
import com.alibaba.csp.sentinel.slots.system.SystemBlockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

/**
 * Week 6 Demo 1: 统一限流/熔断异常处理器
 *
 * 作用：所有被 Sentinel 拦截的 HTTP 请求都会走这里，统一返回标准 JSON 响应。
 *
 * 注册方式：声明为 Spring Bean（@Component），Sentinel 自动发现并使用。
 *
 * 触发场景：
 *   FlowException       → 流控触发（QPS/线程数超限）
 *   DegradeException    → 熔断触发（慢调用/异常比例过高）
 *   ParamFlowException  → 热点参数限流触发
 *   SystemBlockException→ 系统保护触发（CPU/Load 过高）
 *   AuthorityException  → 授权规则触发（黑白名单）
 */
@Component
public class DemoWeek6BlockExceptionHandler implements BlockExceptionHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       String resourceName, BlockException e) throws Exception {
        response.setContentType("application/json;charset=UTF-8");

        String code;
        String msg;

        if (e instanceof FlowException) {
            response.setStatus(429);
            code = "FLOW_LIMIT";
            msg = "请求过于频繁，请稍后重试";
        } else if (e instanceof DegradeException) {
            response.setStatus(429);
            code = "CIRCUIT_OPEN";
            msg = "服务暂时不可用，请稍后重试";
        } else if (e instanceof ParamFlowException) {
            response.setStatus(429);
            code = "PARAM_FLOW_LIMIT";
            msg = "当前请求参数访问过于频繁";
        } else if (e instanceof SystemBlockException) {
            response.setStatus(429);
            code = "SYSTEM_PROTECT";
            msg = "系统繁忙，请稍后重试";
        } else if (e instanceof AuthorityException) {
            response.setStatus(403);
            code = "AUTHORITY_DENY";
            msg = "无访问权限";
        } else {
            response.setStatus(429);
            code = "BLOCKED";
            msg = "服务限流";
        }

        String json = String.format(
            "{\"success\":false,\"code\":\"%s\",\"message\":\"%s\",\"resource\":\"%s\"}",
            code, msg, resourceName
        );
        response.getWriter().write(json);
    }
}
