package com.malinghan.masentinal.stage2.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

//sentinel-core
//sentinel-parameter-flow-control
//主要演示：热点参数限流
//方案1：统一默认阈值
//方案2： 例外项目单独配置阈值
public class DemoWeek4HotParam {
    //rule name
    public static final String RESOURCE_NAME= "queryProduct";

    public static void main(String[] args) {
        initParamFlowRules();
        System.out.println("=== test hot param ===");
        for (int i = 0; i < 6; i++) {
            testQuery("product_100");
        }

        System.out.println("====  test vip items , qps 100");
        for (int i = 0; i < 6; i++) {
            testQuery("vip_items_999");
        }

        System.out.println("====  test blacklist items , qps 1");
        for (int i = 0; i < 6; i++) {
            testQuery("blacklist_items_666");
        }
    }

    private static void initParamFlowRules() {
        //基于参数配置的限流规则
        ParamFlowRule rule = new ParamFlowRule(RESOURCE_NAME);
        //prarameter index 0 is productId
        rule.setParamIdx(0);
        //基于QPS限流
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(3);

        //special condition : vip product Id
        ParamFlowItem vipItem = new ParamFlowItem();
        vipItem.setObject("vip_items_999");
        vipItem.setClassType(String.class.getName());
        vipItem.setCount(10);

        //special condition : blacklist product Id
        ParamFlowItem blackItem = new ParamFlowItem();
        blackItem.setObject("blacklist_items_666");
        blackItem.setClassType(String.class.getName());
        blackItem.setCount(1);

        List<ParamFlowItem> items = new ArrayList<>();
        items.add(vipItem);
        items.add(blackItem);
        rule.setParamFlowItemList(items);

//        rule.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER);
//        rule.setMaxQueueingTimeMs(2000); // 超过 500ms 等待则拒绝

        ParamFlowRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("hot param loaded");
        System.out.println("  default threshold: QPS=3");
        System.out.println("  vip product Id: QPS=10");
        System.out.println("  blacklist product Id: QPS=1");
    }

    private static void testQuery(String productId) {
        try (Entry entry = SphU.entry(RESOURCE_NAME, EntryType.IN, 1, productId)) {
            System.out.println("  [pass] query product: " + productId);
        } catch (BlockException e) {
            System.out.println("  [block] query product: " + productId);
        }
    }
}
