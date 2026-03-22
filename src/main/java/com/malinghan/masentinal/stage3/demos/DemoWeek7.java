package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;

import java.util.List;

/**
 * Week 7: 规则持久化与动态数据源
 *
 * 演示内容：
 * 1. 使用 Nacos 作为动态数据源
 * 2. 规则变更实时推送到应用
 * 3. Pull 模式 vs Push 模式对比
 *
 * 依赖：
 * - sentinel-datasource-nacos
 * - nacos-client
 *
 * 运行前提：
 * 1. 启动 Nacos Server (localhost:8848)
 * 2. 在 Nacos 中创建配置：
 *    - Data ID: sentinel-demo-flow-rules
 *    - Group: SENTINEL_GROUP
 *    - 配置内容见下方 NACOS_RULE_EXAMPLE
 */
public class DemoWeek7 {

    private static final String NACOS_SERVER_ADDR = "localhost:8848";
    private static final String GROUP_ID = "SENTINEL_GROUP";
    private static final String DATA_ID = "sentinel-demo-flow-rules";

    /**
     * Nacos 中配置的规则示例（JSON 格式）
     *
     * [
     *   {
     *     "resource": "testResource",
     *     "grade": 1,
     *     "count": 5,
     *     "limitApp": "default",
     *     "strategy": 0,
     *     "controlBehavior": 0
     *   }
     * ]
     *
     * 字段说明：
     * - resource: 资源名
     * - grade: 限流阈值类型 (0=线程数, 1=QPS)
     * - count: 限流阈值
     * - limitApp: 来源应用
     * - strategy: 流控模式 (0=直接, 1=关联, 2=链路)
     * - controlBehavior: 流控效果 (0=快速失败, 1=Warm Up, 2=排队等待)
     */
    private static final String NACOS_RULE_EXAMPLE = """
            [
              {
                "resource": "testResource",
                "grade": 1,
                "count": 5,
                "limitApp": "default",
                "strategy": 0,
                "controlBehavior": 0
              }
            ]
            """;

    public static void main(String[] args) throws Exception {
        System.out.println("=== Week 7: 规则持久化与动态数据源 ===\n");

        // 演示1：初始化 Nacos 数据源
        System.out.println("【演示1】初始化 Nacos 数据源");
        initNacosDataSource();

        // 演示2：查看当前规则
        System.out.println("\n【演示2】查看当前加载的规则");
        printCurrentRules();

        // 演示3：模拟规则变更
        System.out.println("\n【演示3】等待 Nacos 规则变更...");
        System.out.println("请在 Nacos 控制台修改规则，观察应用自动更新");
        System.out.println("Nacos 控制台地址: http://localhost:8848/nacos");
        System.out.println("Data ID: " + DATA_ID);
        System.out.println("Group: " + GROUP_ID);
        System.out.println("\n修改规则后，应用会自动打印新规则（无需重启）");

        // 保持应用运行，监听规则变更
        Thread.sleep(300000); // 5分钟
    }

    /**
     * 初始化 Nacos 数据源
     *
     * 工作原理：
     * 1. NacosDataSource 连接到 Nacos Server
     * 2. 监听指定的 Data ID
     * 3. 当配置变更时，自动拉取新规则
     * 4. 调用 FlowRuleManager.loadRules() 更新内存规则
     */
    private static void initNacosDataSource() {
        try {
            // 创建 Nacos 数据源
            ReadableDataSource<String, List<FlowRule>> dataSource = new NacosDataSource<>(
                NACOS_SERVER_ADDR,  // Nacos 地址
                GROUP_ID,           // 分组
                DATA_ID,            // 配置 ID
                source -> JSON.parseObject(source, new TypeReference<List<FlowRule>>() {})  // JSON 解析器
            );

            // 注册数据源到 FlowRuleManager
            FlowRuleManager.register2Property(dataSource.getProperty());

            System.out.println("✓ Nacos 数据源初始化成功");
            System.out.println("  - Nacos 地址: " + NACOS_SERVER_ADDR);
            System.out.println("  - Data ID: " + DATA_ID);
            System.out.println("  - Group: " + GROUP_ID);

            // 添加规则变更监听器
            dataSource.getProperty().addListener(new com.alibaba.csp.sentinel.property.PropertyListener<List<FlowRule>>() {
                @Override
                public void configUpdate(List<FlowRule> newRules) {
                    System.out.println("\n>>> 检测到规则变更！");
                    System.out.println(">>> 新规则数量: " + (newRules == null ? 0 : newRules.size()));
                    if (newRules != null && !newRules.isEmpty()) {
                        newRules.forEach(rule -> {
                            System.out.println("  - 资源: " + rule.getResource() +
                                             ", QPS阈值: " + rule.getCount());
                        });
                    }
                }

                @Override
                public void configLoad(List<FlowRule> value) {
                    // 初始加载时调用
                }
            });

        } catch (Exception e) {
            System.err.println("✗ Nacos 数据源初始化失败: " + e.getMessage());
            System.err.println("\n请确保：");
            System.err.println("1. Nacos Server 已启动 (localhost:8848)");
            System.err.println("2. 在 Nacos 中创建了配置：");
            System.err.println("   Data ID: " + DATA_ID);
            System.err.println("   Group: " + GROUP_ID);
            System.err.println("   配置内容: " + NACOS_RULE_EXAMPLE);
            throw new RuntimeException(e);
        }
    }

    /**
     * 打印当前生效的规则
     */
    private static void printCurrentRules() {
        List<FlowRule> rules = FlowRuleManager.getRules();
        if (rules == null || rules.isEmpty()) {
            System.out.println("当前无规则（请在 Nacos 中配置规则）");
            return;
        }

        System.out.println("当前生效的规则数量: " + rules.size());
        rules.forEach(rule -> {
            System.out.println("  - 资源: " + rule.getResource());
            System.out.println("    阈值类型: " + (rule.getGrade() == 0 ? "线程数" : "QPS"));
            System.out.println("    阈值: " + rule.getCount());
            System.out.println("    流控模式: " + getStrategyName(rule.getStrategy()));
            System.out.println("    流控效果: " + getControlBehaviorName(rule.getControlBehavior()));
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
