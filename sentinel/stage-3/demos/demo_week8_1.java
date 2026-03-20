// 文件名：demo_week8_1.java
// 运行方式：引入 sentinel-cluster-client-default 和 sentinel-cluster-server-default 依赖后运行
// 说明：演示集群限流的 Token Client 初始化和规则配置

import com.alibaba.csp.sentinel.cluster.ClusterStateManager;
import com.alibaba.csp.sentinel.cluster.client.config.ClusterClientAssignConfig;
import com.alibaba.csp.sentinel.cluster.client.config.ClusterClientConfig;
import com.alibaba.csp.sentinel.cluster.client.config.ClusterClientConfigManager;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.ClusterFlowConfig;
import com.alibaba.csp.sentinel.cluster.flow.rule.ClusterFlowRuleManager;

import java.util.Collections;

public class demo_week8_1 {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== 演示1：将当前实例配置为 Token Client ===");
        setupTokenClient();

        System.out.println("\n=== 演示2：配置集群限流规则 ===");
        setupClusterFlowRule();

        System.out.println("\n=== 演示3：将当前实例切换为 Token Server（嵌入模式）===");
        switchToTokenServer();

        System.out.println("\n配置完成，实际集群限流需要多个实例协同工作");
        System.out.println("请参考官方文档：https://github.com/alibaba/Sentinel/wiki/集群流量控制");
    }

    /**
     * 配置当前实例为 Token Client
     * 指定 Token Server 的地址和端口
     */
    private static void setupTokenClient() {
        // 设置 Token Server 连接地址
        ClusterClientAssignConfig assignConfig = new ClusterClientAssignConfig();
        assignConfig.setServerHost("127.0.0.1");   // Token Server IP
        assignConfig.setServerPort(11111);          // Token Server 端口（默认 11111）
        ClusterClientConfigManager.applyNewAssignConfig(assignConfig);

        // 设置 Token Client 请求超时（超时后降级到本地限流）
        ClusterClientConfig clientConfig = new ClusterClientConfig();
        clientConfig.setRequestTimeout(20);         // 20ms 超时
        ClusterClientConfigManager.applyNewConfig(clientConfig);

        // 将当前实例切换为 Token Client 模式
        ClusterStateManager.applyState(ClusterStateManager.CLUSTER_CLIENT);

        System.out.println("Token Client 配置完成");
        System.out.println("  Token Server: 127.0.0.1:11111");
        System.out.println("  请求超时: 20ms");
    }

    /**
     * 配置集群限流规则
     * 关键：clusterMode=true，flowId 全局唯一
     */
    private static void setupClusterFlowRule() {
        FlowRule rule = new FlowRule("queryOrder");
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        // 集群总 QPS 阈值（所有实例共享）
        rule.setCount(300);
        // 开启集群模式
        rule.setClusterMode(true);

        // 集群流控配置
        ClusterFlowConfig clusterConfig = new ClusterFlowConfig();
        // 全局唯一规则 ID，集群内所有实例的同一条规则必须使用相同 ID
        clusterConfig.setFlowId(10001L);
        // 阈值类型：FLOW_THRESHOLD_GLOBAL = 全局总阈值
        clusterConfig.setThresholdType(ClusterRuleConstant.FLOW_THRESHOLD_GLOBAL);
        // Token Server 不可用时，降级到本地限流（强烈建议开启）
        clusterConfig.setFallbackToLocalWhenFail(true);

        rule.setClusterConfig(clusterConfig);

        FlowRuleManager.loadRules(Collections.singletonList(rule));

        System.out.println("集群限流规则配置完成");
        System.out.println("  资源: queryOrder");
        System.out.println("  集群总 QPS 阈值: 300");
        System.out.println("  规则 ID: 10001");
        System.out.println("  Token Server 不可用时: 降级到本地限流");
    }

    /**
     * 将当前实例切换为 Token Server（嵌入模式）
     * 该实例同时承担 Token Server 和 Token Client 的职责
     */
    private static void switchToTokenServer() {
        // 切换为 Token Server 模式
        ClusterStateManager.applyState(ClusterStateManager.CLUSTER_SERVER);

        System.out.println("当前实例已切换为 Token Server（嵌入模式）");
        System.out.println("监听端口: 11111");
        System.out.println("其他实例的 Token Client 可以连接到此实例");

        // 如果需要切换回 Token Client 模式：
        // ClusterStateManager.applyState(ClusterStateManager.CLUSTER_CLIENT);
    }
}

// 注意：ClusterRuleConstant 需要从 sentinel-cluster-common 包中引入
// import com.alibaba.csp.sentinel.cluster.ClusterRuleConstant;
