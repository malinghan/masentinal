package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.context.ContextUtil;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;

import java.util.Collections;

/**
 * Week 5 Demo 2: 授权规则（黑白名单）
 *
 * 演示两种模式：
 *   - 白名单：只允许指定来源访问
 *   - 黑名单：拒绝指定来源访问
 *
 * 关键：来源（origin）通过 ContextUtil.enter(context, origin) 传入
 * 生产中由 RequestOriginParser 从 HTTP Header 解析
 */
public class DemoWeek5AuthorityRule {

    public static void main(String[] args) {
        System.out.println("=== Week 5 Demo 2: 授权规则（黑白名单）===\n");

        demoWhiteList();
        System.out.println();
        demoBlackList();
    }

    /**
     * 演示1：白名单模式
     * 只有 internal-service 和 admin 可以访问
     */
    private static void demoWhiteList() {
        System.out.println("【演示1】白名单模式");
        System.out.println("─".repeat(50));

        AuthorityRule rule = new AuthorityRule();
        rule.setResource("sensitiveApi");
        rule.setStrategy(RuleConstant.AUTHORITY_WHITE);
        rule.setLimitApp("internal-service,admin");
        AuthorityRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("白名单: [internal-service, admin]");
        System.out.println();

        callWithOrigin("sensitiveApi", "internal-service"); // ✓ 白名单内
        callWithOrigin("sensitiveApi", "admin");            // ✓ 白名单内
        callWithOrigin("sensitiveApi", "external-client"); // ✗ 不在白名单
        callWithOrigin("sensitiveApi", "unknown");          // ✗ 不在白名单
    }

    /**
     * 演示2：黑名单模式
     * 拒绝 blocked-service 访问，其他来源放行
     */
    private static void demoBlackList() {
        System.out.println("【演示2】黑名单模式");
        System.out.println("─".repeat(50));

        AuthorityRule rule = new AuthorityRule();
        rule.setResource("publicApi");
        rule.setStrategy(RuleConstant.AUTHORITY_BLACK);
        rule.setLimitApp("blocked-service,crawler");
        AuthorityRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("黑名单: [blocked-service, crawler]");
        System.out.println();

        callWithOrigin("publicApi", "normal-client");   // ✓ 不在黑名单
        callWithOrigin("publicApi", "mobile-app");      // ✓ 不在黑名单
        callWithOrigin("publicApi", "blocked-service"); // ✗ 黑名单内
        callWithOrigin("publicApi", "crawler");         // ✗ 黑名单内
    }

    private static void callWithOrigin(String resource, String origin) {
        ContextUtil.enter("web-context", origin);
        try (Entry entry = SphU.entry(resource, EntryType.IN)) {
            System.out.printf("  [通过] origin=%-20s 访问成功%n", origin);
        } catch (BlockException e) {
            System.out.printf("  [拒绝] origin=%-20s 被授权规则拦截%n", origin);
        } finally {
            ContextUtil.exit();
        }
    }
}
