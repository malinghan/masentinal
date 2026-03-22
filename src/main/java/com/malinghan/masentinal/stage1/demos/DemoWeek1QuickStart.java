package com.malinghan.masentinal.stage1.demos;

import java.util.ArrayList;
import java.util.List;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.node.Node;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;

public class DemoWeek1QuickStart {

    public static final String RESOURCE_NAME= "HelloSentinel";

    public static void main(String[] args) {
       initFlowRules();
        for (int i = 0; i < 100; i++) {
            doSomething(i);
        }
    }

    /**
     * 初始化流控规则：对 HelloSentinel 资源限制每秒最多 3 个请求
     */
    private static void initFlowRules() {
        List<FlowRule> rules = new ArrayList<>();

        FlowRule rule = new FlowRule();
        rule.setResource(RESOURCE_NAME);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(3);

        rules.add(rule);
        FlowRuleManager.loadRules(rules);

        System.out.println("[DemoWeek1] flow control rule loaded" + RESOURCE_NAME + " QPS limit = 3");
    }

    private static void doSomething(int index) {
        //SphU.entry
        try (Entry entry = SphU.entry(RESOURCE_NAME)) {
            //这里面写实际的业务逻辑
            Node node =entry.getCurNode() ;
            System.out.println(node.getClass());
            entry.getCompleteTimestamp() ;
            System.out.println("[DemoWeek1] request #" + index + " passed");
        } catch (BlockException e) {
            //这里写降级逻辑
            //when BlockException means that the request is blocked, so we can do some fallback logic here
            System.out.println("[DemoWeek1] request #" + index + " blocked");
        }
    }
}
