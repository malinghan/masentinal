package com.malinghan.masentinal.stage3.demos;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.datasource.FileRefreshableDataSource;
import com.alibaba.csp.sentinel.datasource.FileWritableDataSource;
import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.WritableDataSource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.transport.util.WritableDataSourceRegistry;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Week 7 Demo 3: Pull 模式演示（基于本地文件）
 *
 * 演示内容：
 * 1. 使用本地文件作为数据源
 * 2. 应用定时拉取规则文件
 * 3. 对比 Pull 模式和 Push 模式的延迟
 *
 * Pull 模式特点：
 * - 应用主动拉取规则
 * - 有延迟（默认 3 秒轮询一次）
 * - 实现简单，不依赖配置中心
 */
public class DemoWeek7PullMode {

    private static final String RULE_FILE_PATH = System.getProperty("user.home") + "/sentinel/rules/flow-rules.json";
    private static final String RESOURCE_NAME = "testResource";

    public static void main(String[] args) throws Exception {
        System.out.println("=== Week 7 Demo 3: Pull 模式演示 ===\n");

        // 步骤1：初始化文件数据源（Pull 模式）
        System.out.println("【步骤1】初始化文件数据源（Pull 模式）");
        initFileDataSource();
        Thread.sleep(2000);

        // 步骤2：创建初始规则文件
        System.out.println("\n【步骤2】创建初始规则文件");
        createInitialRuleFile(5);
        Thread.sleep(4000); // 等待拉取（默认 3 秒轮询）

        // 步骤3：测试初始规则
        System.out.println("\n【步骤3】测试初始规则（QPS=5）");
        testRequests(10);
        Thread.sleep(2000);

        // 步骤4：修改规则文件
        System.out.println("\n【步骤4】修改规则文件（QPS=10）");
        System.out.println("修改规则文件: " + RULE_FILE_PATH);
        createInitialRuleFile(10);
        System.out.println("✓ 规则文件已修改");

        // 步骤5：观察延迟
        System.out.println("\n【步骤5】观察 Pull 模式的延迟");
        System.out.println("Pull 模式每 3 秒拉取一次，规则变更最多延迟 3 秒");
        for (int i = 1; i <= 5; i++) {
            System.out.println("\n等待 " + i + " 秒...");
            Thread.sleep(1000);
            printCurrentRules();
        }

        // 步骤6：再次测试
        System.out.println("\n【步骤6】再次测试（观察新规则是否生效）");
        testRequests(15);

        System.out.println("\n=== Pull 模式总结 ===");
        System.out.println("优点：");
        System.out.println("  ✓ 实现简单，不依赖配置中心");
        System.out.println("  ✓ 规则可以持久化到文件");
        System.out.println("缺点：");
        System.out.println("  ✗ 有延迟（默认 3 秒）");
        System.out.println("  ✗ 规则变更不实时");
        System.out.println("\n对比 Push 模式：");
        System.out.println("  Push 模式：毫秒级生效");
        System.out.println("  Pull 模式：秒级生效");
    }

    /**
     * 初始化文件数据源（Pull 模式）
     */
    private static void initFileDataSource() throws IOException {
        // 确保目录存在
        File ruleFile = new File(RULE_FILE_PATH);
        if (!ruleFile.getParentFile().exists()) {
            ruleFile.getParentFile().mkdirs();
        }

        // 创建可读数据源（定时拉取）
        ReadableDataSource<String, List<FlowRule>> readableDataSource = new FileRefreshableDataSource<>(
            RULE_FILE_PATH,
            source -> JSON.parseObject(source, new TypeReference<List<FlowRule>>() {})
        );

        // 注册到 FlowRuleManager
        FlowRuleManager.register2Property(readableDataSource.getProperty());

        // 创建可写数据源（用于规则持久化）
        WritableDataSource<List<FlowRule>> writableDataSource = new FileWritableDataSource<>(
            RULE_FILE_PATH,
            value -> JSON.toJSONString(value)
        );

        // 注册可写数据源
        WritableDataSourceRegistry.registerFlowDataSource(writableDataSource);

        System.out.println("✓ 文件数据源初始化成功");
        System.out.println("  规则文件: " + RULE_FILE_PATH);
        System.out.println("  轮询间隔: 3 秒（默认）");
    }

    private <T> String encodeJson(T t) {
        return JSON.toJSONString(t);
    }

    /**
     * 创建初始规则文件
     */
    private static void createInitialRuleFile(int qps) throws IOException {
        FlowRule rule = new FlowRule(RESOURCE_NAME);
        rule.setGrade(1); // QPS
        rule.setCount(qps);

        String json = JSON.toJSONString(List.of(rule));
        java.nio.file.Files.writeString(
            new File(RULE_FILE_PATH).toPath(),
            json
        );

        System.out.println("✓ 规则文件已创建/更新");
        System.out.println("  QPS 阈值: " + qps);
    }

    /**
     * 测试请求
     */
    private static void testRequests(int count) {
        int passCount = 0;
        int blockCount = 0;

        for (int i = 1; i <= count; i++) {
            Entry entry = null;
            try {
                entry = SphU.entry(RESOURCE_NAME);
                passCount++;
                System.out.print("✓");
            } catch (BlockException e) {
                blockCount++;
                System.out.print("✗");
            } finally {
                if (entry != null) {
                    entry.exit();
                }
            }

            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        System.out.println("\n统计: 通过 " + passCount + " 个, 限流 " + blockCount + " 个");
    }

    /**
     * 打印当前规则
     */
    private static void printCurrentRules() {
        List<FlowRule> rules = FlowRuleManager.getRules();
        if (rules == null || rules.isEmpty()) {
            System.out.println("  当前无规则");
            return;
        }

        rules.forEach(rule -> {
            System.out.println("  当前规则: 资源=" + rule.getResource() + ", QPS=" + rule.getCount());
        });
    }
}
