package com.malinghan.masentinal.stage1.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;

import java.util.ArrayList;
import java.util.List;

public class DemoWeek2FlowControl {

    public static final String RESOURCE_FAST_FAIL = "FastFailResource";
    public static final String RESOURCE_WARM_UP   = "WarmUpResource";
    public static final String RESOURCE_RATE_LIMIT = "RateLimiterResource";

    private static void initRules() {
        List<FlowRule> rules = new ArrayList<>();

        // 1. 快速失败
        FlowRule fastFail = new FlowRule(RESOURCE_FAST_FAIL);
        fastFail.setGrade(RuleConstant.FLOW_GRADE_QPS);
        fastFail.setCount(2);
        fastFail.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_DEFAULT); // 快速失败
        rules.add(fastFail);

        // 2. 排队等待. QPS 上限 2，最多等 500ms, 排队等待（匀速通过）
        FlowRule rateLimiter = new FlowRule(RESOURCE_RATE_LIMIT);
        rateLimiter.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rateLimiter.setCount(2);
        rateLimiter.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER);
        rateLimiter.setMaxQueueingTimeMs(500); // 超过 500ms 等待则拒绝
        rules.add(rateLimiter);

        // 3. Warm Up 预热
        // 达到Qps 上限 6，预热 5 秒
        // 预热期间阈值从 2 升到 6 前 5 秒阈值从 2 升到 6
        FlowRule warmUp = new FlowRule(RESOURCE_WARM_UP);
        warmUp.setGrade(RuleConstant.FLOW_GRADE_QPS);
        warmUp.setCount(6); // QPS 上限 6
        warmUp.setControlBehavior(RuleConstant.CONTROL_BEHAVIOR_WARM_UP);
        warmUp.setWarmUpPeriodSec(5); // 5 秒预热期
        rules.add(warmUp);

        FlowRuleManager.loadRules(rules);
        System.out.println("规则加载完成");

    }

    public static void main(String[] args) throws InterruptedException {
            initRules();

        System.out.println("fall fast===");

        demoFastFail();

        System.out.println("queue wait===");

        demoRateLimiter();

        System.out.println("warm up===");

        demoWarmUp();
    }

    private static void demoFastFail() throws InterruptedException {
        for (int i = 0; i < 10; i++) {
            try (Entry entry = SphU.entry(RESOURCE_FAST_FAIL)) {
                System.out.println("  [快速失败] 尝试第 " + i + " 次");
            } catch (BlockException e) {
                System.out.println("[快速失败] 请求... 拒绝");
            }
            System.out.println("fail fast ====");
        }
    }

    //qps = 2 time out = 500ms
    private static void demoRateLimiter() {
        long start = System.currentTimeMillis();
        for (int i = 0; i < 5; i++) {
            try (Entry entry = SphU.entry(RESOURCE_RATE_LIMIT)) {
                long elapsed = System.currentTimeMillis() - start;
                System.out.println("  [排队等待] 尝试第 " + i + " 次" + elapsed + "ms");
            } catch (BlockException e) {
                //这里有一个等待超时配置 500ms
                long elapsed = System.currentTimeMillis() - start;
                System.out.println("[排队等待] 尝试第 " + i + " 次 拒绝" + elapsed + "ms");
            }
        }
    }

    private static void demoWarmUp() throws InterruptedException{
        //模拟 8 秒内每秒发 5 个请求，观察前 5 秒（预热期）通过率较低
        for (int sec = 0; sec < 8; sec++) {
            int passed = 0, blocked = 0;
            for (int i = 0; i < 5; i++) {
                try (Entry entry = SphU.entry(RESOURCE_WARM_UP)) {
                    passed++;
                } catch (BlockException e) {
                    blocked++;
                }
            }
            System.out.println(" [warm up] " + (sec + 1) + "s：通过=" + passed + " 拒绝=" + blocked);
            Thread.sleep(1000);
        }
    }
}
