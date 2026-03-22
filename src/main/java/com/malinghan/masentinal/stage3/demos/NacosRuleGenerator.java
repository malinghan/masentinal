package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.fastjson.JSON;

import java.util.ArrayList;
import java.util.List;

/**
 * Week 7 工具类: Nacos 规则配置生成器
 *
 * 用途：
 * 1. 生成标准的 Nacos 规则配置 JSON
 * 2. 避免手写 JSON 出错
 * 3. 提供各种规则的配置模板
 */
public class NacosRuleGenerator {

    public static void main(String[] args) {
        System.out.println("=== Nacos 规则配置生成器 ===\n");

        // 生成流控规则
        System.out.println("【1】流控规则配置（flow-rules）");
        System.out.println(generateFlowRules());
        System.out.println();

        // 生成熔断规则
        System.out.println("【2】熔断规则配置（degrade-rules）");
        System.out.println(generateDegradeRules());
        System.out.println();

        // 生成热点参数规则
        System.out.println("【3】热点参数规则配置（param-flow-rules）");
        System.out.println(generateParamFlowRules());
        System.out.println();

        // 生成系统规则
        System.out.println("【4】系统规则配置（system-rules）");
        System.out.println(generateSystemRules());
        System.out.println();

        // 生成授权规则
        System.out.println("【5】授权规则配置（authority-rules）");
        System.out.println(generateAuthorityRules());
        System.out.println();

        System.out.println("=== 使用说明 ===");
        System.out.println("1. 复制上面的 JSON 配置");
        System.out.println("2. 登录 Nacos 控制台 (http://localhost:8848/nacos)");
        System.out.println("3. 创建对应的配置项");
        System.out.println("4. 粘贴 JSON 内容并发布");
    }

    /**
     * 生成流控规则配置
     */
    public static String generateFlowRules() {
        List<FlowRule> rules = new ArrayList<>();

        // 规则1: 订单创建接口限流
        FlowRule rule1 = new FlowRule("/api/order/create");
        rule1.setGrade(1);              // QPS
        rule1.setCount(100);            // 阈值 100
        rule1.setLimitApp("default");   // 所有来源
        rule1.setStrategy(0);           // 直接模式
        rule1.setControlBehavior(0);    // 快速失败
        rules.add(rule1);

        // 规则2: 订单查询接口限流（排队等待）
        FlowRule rule2 = new FlowRule("/api/order/query");
        rule2.setGrade(1);
        rule2.setCount(500);
        rule2.setLimitApp("default");
        rule2.setStrategy(0);
        rule2.setControlBehavior(2);    // 排队等待
        rule2.setMaxQueueingTimeMs(2000); // 最大等待 2 秒
        rules.add(rule2);

        // 规则3: 支付接口限流（Warm Up）
        FlowRule rule3 = new FlowRule("/api/payment/pay");
        rule3.setGrade(1);
        rule3.setCount(200);
        rule3.setLimitApp("default");
        rule3.setStrategy(0);
        rule3.setControlBehavior(1);    // Warm Up
        rule3.setWarmUpPeriodSec(10);   // 预热 10 秒
        rules.add(rule3);

        return JSON.toJSONString(rules, true);
    }

    /**
     * 生成熔断规则配置
     */
    public static String generateDegradeRules() {
        List<DegradeRule> rules = new ArrayList<>();

        // 规则1: 慢调用比例熔断
        DegradeRule rule1 = new DegradeRule("paymentService");
        rule1.setGrade(0);                  // 慢调用比例
        rule1.setCount(500);                // RT 阈值 500ms
        rule1.setTimeWindow(10);            // 熔断时长 10 秒
        rule1.setMinRequestAmount(5);       // 最小请求数 5
        rule1.setSlowRatioThreshold(0.5);   // 慢调用比例 50%
        rule1.setStatIntervalMs(1000);      // 统计时长 1 秒
        rules.add(rule1);

        // 规则2: 异常比例熔断
        DegradeRule rule2 = new DegradeRule("inventoryService");
        rule2.setGrade(1);                  // 异常比例
        rule2.setCount(0.5);                // 异常比例 50%
        rule2.setTimeWindow(10);
        rule2.setMinRequestAmount(5);
        rule2.setStatIntervalMs(1000);
        rules.add(rule2);

        // 规则3: 异常数熔断
        DegradeRule rule3 = new DegradeRule("notificationService");
        rule3.setGrade(2);                  // 异常数
        rule3.setCount(10);                 // 异常数 10
        rule3.setTimeWindow(60);            // 熔断 60 秒
        rule3.setMinRequestAmount(5);
        rule3.setStatIntervalMs(60000);     // 统计时长 60 秒
        rules.add(rule3);

        return JSON.toJSONString(rules, true);
    }

    /**
     * 生成热点参数规则配置
     */
    public static String generateParamFlowRules() {
        List<ParamFlowRule> rules = new ArrayList<>();

        // 规则1: 商品详情页热点限流
        ParamFlowRule rule1 = new ParamFlowRule("getProductDetail");
        rule1.setParamIdx(0);               // 第 0 个参数（productId）
        rule1.setGrade(1);                  // QPS
        rule1.setCount(10);                 // 默认阈值 10
        rule1.setDurationInSec(1);
        // 注意: ParamFlowItem 需要在代码中配置，JSON 不支持
        rules.add(rule1);

        return JSON.toJSONString(rules, true);
    }

    /**
     * 生成系统规则配置
     */
    public static String generateSystemRules() {
        List<SystemRule> rules = new ArrayList<>();

        // 规则1: CPU 使用率保护
        SystemRule rule1 = new SystemRule();
        rule1.setHighestCpuUsage(0.9);      // CPU > 90% 触发保护

        // 规则2: 系统负载保护（仅 Linux）
        SystemRule rule2 = new SystemRule();
        rule2.setHighestSystemLoad(8.0);    // Load > 8.0 触发保护

        // 规则3: 平均 RT 保护
        SystemRule rule3 = new SystemRule();
        rule3.setAvgRt(1000);               // 平均 RT > 1000ms 触发保护

        rules.add(rule1);
        rules.add(rule2);
        rules.add(rule3);

        return JSON.toJSONString(rules, true);
    }

    /**
     * 生成授权规则配置
     */
    public static String generateAuthorityRules() {
        List<AuthorityRule> rules = new ArrayList<>();

        // 规则1: 白名单（只允许指定应用访问）
        AuthorityRule rule1 = new AuthorityRule();
        rule1.setResource("/api/admin/users");
        rule1.setStrategy(0);               // 白名单
        rule1.setLimitApp("admin-app,manager-app");

        // 规则2: 黑名单（拒绝指定应用访问）
        AuthorityRule rule2 = new AuthorityRule();
        rule2.setResource("/api/sensitive/data");
        rule2.setStrategy(1);               // 黑名单
        rule2.setLimitApp("untrusted-app");

        rules.add(rule1);
        rules.add(rule2);

        return JSON.toJSONString(rules, true);
    }
}
