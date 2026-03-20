// 文件名：demo_week4_1.java
// 运行方式：引入 sentinel-core 和 sentinel-parameter-flow-control 依赖后运行 main 方法
// 说明：演示热点参数限流——默认阈值 vs 例外项的不同限流行为

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.statistic.base.LeapArray;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class demo_week4_1 {

    private static final String RESOURCE = "queryProduct";

    public static void main(String[] args) {
        initParamFlowRules();

        System.out.println("=== 测试普通商品（默认阈值 QPS=3）===");
        // 普通商品 ID，走默认阈值
        for (int i = 0; i < 6; i++) {
            testQuery("普通商品_100");
        }

        System.out.println("\n=== 测试 VIP 商品（例外项 QPS=10）===");
        // VIP 商品 ID，走例外项阈值（更高）
        for (int i = 0; i < 6; i++) {
            testQuery("VIP商品_999");
        }

        System.out.println("\n=== 测试黑名单商品（例外项 QPS=1）===");
        // 黑名单商品，走例外项阈值（更低）
        for (int i = 0; i < 4; i++) {
            testQuery("黑名单商品_666");
        }
    }

    /**
     * 初始化热点参数规则
     */
    private static void initParamFlowRules() {
        ParamFlowRule rule = new ParamFlowRule(RESOURCE);
        // 对第 0 个参数（productId）进行热点限流
        rule.setParamIdx(0);
        // 按 QPS 限流
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        // 默认阈值：任意参数值每秒最多 3 次
        rule.setCount(3);

        // 例外项1：VIP 商品 QPS 上限提高到 10
        ParamFlowItem vipItem = new ParamFlowItem();
        vipItem.setObject("VIP商品_999");
        vipItem.setClassType(String.class.getName());
        vipItem.setCount(10);

        // 例外项2：黑名单商品 QPS 上限降低到 1
        ParamFlowItem blackItem = new ParamFlowItem();
        blackItem.setObject("黑名单商品_666");
        blackItem.setClassType(String.class.getName());
        blackItem.setCount(1);

        List<ParamFlowItem> items = new ArrayList<>();
        items.add(vipItem);
        items.add(blackItem);
        rule.setParamFlowItemList(items);

        ParamFlowRuleManager.loadRules(Collections.singletonList(rule));
        System.out.println("热点参数规则加载完成");
        System.out.println("  默认阈值: QPS=3");
        System.out.println("  VIP商品_999: QPS=10");
        System.out.println("  黑名单商品_666: QPS=1\n");
    }

    /**
     * 模拟查询商品，传入 productId 作为热点参数
     */
    private static void testQuery(String productId) {
        // 注意：必须通过 SphU.entry 的第 4 个参数传入热点参数值
        try (Entry entry = SphU.entry(RESOURCE, EntryType.IN, 1, productId)) {
            System.out.println("  [通过] 查询商品: " + productId);
        } catch (BlockException e) {
            System.out.println("  [限流] 商品 " + productId + " 被热点限流");
        }
    }
}
