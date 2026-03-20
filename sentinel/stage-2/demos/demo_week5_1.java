// 文件名：demo_week5_1.java
// 运行方式：引入 sentinel-core 依赖后运行 main 方法
// 说明：演示系统保护规则和授权规则的配置与行为

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.context.ContextUtil;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;

import java.util.Collections;

public class demo_week5_1 {

    private static final String RESOURCE = "sensitiveApi";

    public static void main(String[] args) {
        initSystemRules();
        initAuthorityRules();

        System.out.println("=== 演示授权规则：白名单 ===");

        // 模拟来自白名单服务的请求（应该通过）
        System.out.println("\n来自 internal-service 的请求（白名单内）：");
        for (int i = 0; i < 3; i++) {
            callWithOrigin("internal-service");
        }

        // 模拟来自非白名单服务的请求（应该被拒绝）
        System.out.println("\n来自 external-client 的请求（白名单外）：");
        for (int i = 0; i < 3; i++) {
            callWithOrigin("external-client");
        }

        // 模拟来自 admin 的请求（白名单内）
        System.out.println("\n来自 admin 的请求（白名单内）：");
        for (int i = 0; i < 3; i++) {
            callWithOrigin("admin");
        }
    }

    /**
     * 初始化系统保护规则：CPU 使用率超过 80% 时触发系统保护
     */
    private static void initSystemRules() {
        SystemRule rule = new SystemRule();
        // CPU 使用率阈值：超过 80% 触发系统保护
        rule.setHighestCpuUsage(0.8);
        // 也可以设置其他维度（这里注释掉，避免影响演示）
        // rule.setHighestSystemLoad(3.0);  // Load 阈值（Linux 有效）
        // rule.setAvgRt(500);              // 平均 RT 阈值（ms）
        // rule.setQps(1000);               // 入口总 QPS 阈值
        // rule.setMaxThread(200);          // 最大并发线程数

        SystemRuleManager.loadRules(Collections.singletonList(rule));
        System.out.println("系统保护规则加载：CPU > 80% 触发保护");
    }

    /**
     * 初始化授权规则：白名单，只允许 internal-service 和 admin 访问
     */
    private static void initAuthorityRules() {
        AuthorityRule rule = new AuthorityRule();
        rule.setResource(RESOURCE);
        // 白名单模式：只有名单中的来源才能访问
        rule.setStrategy(RuleConstant.AUTHORITY_WHITE);
        // 多个来源用逗号分隔
        rule.setLimitApp("internal-service,admin");

        AuthorityRuleManager.loadRules(Collections.singletonList(rule));
        System.out.println("授权规则加载：白名单 = [internal-service, admin]\n");
    }

    /**
     * 模拟带来源标识的请求
     * @param origin 请求来源（服务名）
     */
    private static void callWithOrigin(String origin) {
        // 通过 ContextUtil.enter 设置请求来源，模拟 RequestOriginParser 的效果
        ContextUtil.enter("web-context", origin);
        try (Entry entry = SphU.entry(RESOURCE, EntryType.IN)) {
            System.out.println("  [通过] 来源=" + origin + " 访问成功");
        } catch (BlockException e) {
            System.out.println("  [拒绝] 来源=" + origin + " 被授权规则拦截 [" + e.getClass().getSimpleName() + "]");
        } finally {
            // 必须在 finally 中退出 Context，否则会内存泄漏
            ContextUtil.exit();
        }
    }
}
