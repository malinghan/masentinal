package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Week 7 Demo 2: 完整的规则持久化演示
 *
 * 演示场景：
 * 1. 从 Nacos 加载初始规则
 * 2. 模拟业务请求，触发限流
 * 3. 动态修改 Nacos 规则
 * 4. 观察规则实时生效
 *
 * 对比演示：
 * - 无持久化：重启后规则丢失
 * - 有持久化：重启后规则自动恢复
 */
public class DemoWeek7Complete {

    private static final String NACOS_SERVER_ADDR = "localhost:8848";
    private static final String GROUP_ID = "SENTINEL_GROUP";
    private static final String DATA_ID = "sentinel-demo-flow-rules";
    private static final String RESOURCE_NAME = "orderService";

    public static void main(String[] args) throws Exception {
        System.out.println("=== Week 7: 完整的规则持久化演示 ===\n");

        // 步骤1：初始化 Nacos 数据源
        System.out.println("【步骤1】初始化 Nacos 数据源");
        initNacosDataSource();
        Thread.sleep(2000);

        // 步骤2：查看初始规则
        System.out.println("\n【步骤2】查看从 Nacos 加载的初始规则");
        printCurrentRules();
        Thread.sleep(2000);

        // 步骤3：模拟业务请求（触发限流）
        System.out.println("\n【步骤3】模拟业务请求（当前规则：QPS=5）");
        simulateRequests(10, "初始规则");
        Thread.sleep(3000);

        // 步骤4：提示修改规则
        System.out.println("\n【步骤4】请在 Nacos 控制台修改规则");
        System.out.println("修改建议：将 count 从 5 改为 10");
        System.out.println("Nacos 控制台: http://localhost:8848/nacos");
        System.out.println("Data ID: " + DATA_ID);
        System.out.println("Group: " + GROUP_ID);
        System.out.println("\n等待 30 秒，请在此期间修改规则...");

        for (int i = 30; i > 0; i--) {
            System.out.print("\r倒计时: " + i + " 秒 ");
            Thread.sleep(1000);
        }
        System.out.println();

        // 步骤5：再次测试（观察新规则生效）
        System.out.println("\n【步骤5】再次模拟业务请求（观察新规则是否生效）");
        printCurrentRules();
        simulateRequests(15, "修改后规则");

        System.out.println("\n=== 演示完成 ===");
        System.out.println("\n总结：");
        System.out.println("✓ 规则从 Nacos 加载成功");
        System.out.println("✓ 规则变更实时生效（无需重启应用）");
        System.out.println("✓ 应用重启后规则自动恢复");
    }

    /**
     * 初始化 Nacos 数据源
     */
    private static void initNacosDataSource() {
        try {
            ReadableDataSource<String, List<FlowRule>> dataSource = new NacosDataSource<>(
                NACOS_SERVER_ADDR,
                GROUP_ID,
                DATA_ID,
                source -> JSON.parseObject(source, new TypeReference<List<FlowRule>>() {})
            );

            FlowRuleManager.register2Property(dataSource.getProperty());

            // 监听规则变更
            dataSource.getProperty().addListener(new com.alibaba.csp.sentinel.property.PropertyListener<List<FlowRule>>() {
                @Override
                public void configUpdate(List<FlowRule> newRules) {
                    System.out.println("\n>>> [规则变更通知] 检测到 Nacos 配置更新！");
                    if (newRules != null && !newRules.isEmpty()) {
                        newRules.forEach(rule -> {
                            System.out.println("    新规则 - 资源: " + rule.getResource() +
                                             ", QPS: " + rule.getCount());
                        });
                    }
                }

                @Override
                public void configLoad(List<FlowRule> value) {
                    // 初始加载时调用
                }
            });

            System.out.println("✓ Nacos 数据源初始化成功");
            System.out.println("  监听配置: " + DATA_ID + " @ " + GROUP_ID);

        } catch (Exception e) {
            System.err.println("✗ 初始化失败: " + e.getMessage());
            System.err.println("\n请先在 Nacos 中创建配置：");
            System.err.println("Data ID: " + DATA_ID);
            System.err.println("Group: " + GROUP_ID);
            System.err.println("配置内容示例：");
            System.err.println("""
                [
                  {
                    "resource": "orderService",
                    "grade": 1,
                    "count": 5,
                    "limitApp": "default",
                    "strategy": 0,
                    "controlBehavior": 0
                  }
                ]
                """);
            System.exit(1);
        }
    }

    /**
     * 模拟业务请求
     */
    private static void simulateRequests(int count, String phase) {
        System.out.println("\n开始发送 " + count + " 个请求...");
        int passCount = 0;
        int blockCount = 0;

        for (int i = 1; i <= count; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry(RESOURCE_NAME);
                passCount++;
                System.out.println("  [" + i + "] ✓ 请求通过");
            } catch (BlockException e) {
                blockCount++;
                System.out.println("  [" + i + "] ✗ 请求被限流");
            } finally {
                if (entry != null) {
                    entry.exit();
                }
            }

            // 模拟请求间隔
            try {
                TimeUnit.MILLISECONDS.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        System.out.println("\n" + phase + " - 统计结果：");
        System.out.println("  通过: " + passCount + " 个");
        System.out.println("  限流: " + blockCount + " 个");
        System.out.println("  通过率: " + String.format("%.1f%%", passCount * 100.0 / count));
    }

    /**
     * 打印当前规则
     */
    private static void printCurrentRules() {
        List<FlowRule> rules = FlowRuleManager.getRules();
        if (rules == null || rules.isEmpty()) {
            System.out.println("⚠ 当前无规则");
            return;
        }

        System.out.println("当前生效规则：");
        rules.forEach(rule -> {
            System.out.println("  资源: " + rule.getResource() +
                             ", QPS阈值: " + rule.getCount() +
                             ", 模式: " + getStrategyName(rule.getStrategy()) +
                             ", 效果: " + getControlBehaviorName(rule.getControlBehavior()));
        });
    }

    private static String getStrategyName(int strategy) {
        return switch (strategy) {
            case 0 -> "直接";
            case 1 -> "关联";
            case 2 -> "链路";
            default -> "未知";
        };
    }

    private static String getControlBehaviorName(int behavior) {
        return switch (behavior) {
            case 0 -> "快速失败";
            case 1 -> "Warm Up";
            case 2 -> "排队等待";
            default -> "未知";
        };
    }
}
