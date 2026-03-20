# Week 8：集群限流

> 所属阶段：阶段三 · 高级（本阶段共 3 个单元，这是第 2 个）

## 学习目标

完成本单元后你应该能：
- 理解集群限流的应用场景和必要性
- 理解 Token Server 与 Token Client 架构
- 区分嵌入模式和独立模式
- 配置集群限流规则并处理降级策略

---

## 知识点列表

- [ ] 集群限流的应用场景
- [ ] Token Server 与 Token Client 架构
- [ ] 嵌入模式 vs 独立模式
- [ ] 集群限流规则配置
- [ ] 集群限流的降级策略（Token Server 不可用时）

---

## 知识点讲解

### 知识点 1：集群限流的应用场景

**一句话概括**：单机限流在多实例部署时无法精确控制总 QPS，集群限流解决这个问题。

**问题场景**：
```
服务部署了 3 个实例，每个实例单机限流 QPS=100
理论上总 QPS = 300

但实际情况：
- 负载均衡不均匀，某个实例可能承受 200 QPS
- 总 QPS 可能超过 300（每个实例都允许 100）
- 也可能不足 300（流量集中在某几个实例）
```

**集群限流的效果**：
```
3 个实例共享一个 Token Server
总 QPS 阈值 = 300（精确控制）

实例 A 请求 Token → Token Server 判断总量
实例 B 请求 Token → Token Server 判断总量
实例 C 请求 Token → Token Server 判断总量

无论流量如何分布，总 QPS 精确控制在 300
```

**类比说明**：
> 单机限流像每个收费站各自收费，集群限流像所有收费站共用一个总账本，总通行量精确可控。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/集群流量控制

---

### 知识点 2：Token Server 与 Token Client 架构

**一句话概括**：Token Server 是集群的"令牌银行"，Token Client 是"取款机"，每次请求都要去银行取令牌。

**架构图**：
```
                    ┌─────────────────┐
                    │   Token Server  │
                    │  （令牌银行）    │
                    │  维护全局计数器  │
                    └────────┬────────┘
                             │ TCP 通信
              ┌──────────────┼──────────────┐
              ↓              ↓              ↓
    ┌──────────────┐ ┌──────────────┐ ┌──────────────┐
    │ Token Client │ │ Token Client │ │ Token Client │
    │   实例 A     │ │   实例 B     │ │   实例 C     │
    └──────────────┘ └──────────────┘ └──────────────┘
```

**Token 申请流程**：
```
请求到达实例 A
    ↓
Token Client 向 Token Server 发送申请（包含资源名、申请数量）
    ↓
Token Server 检查全局计数器
    ├── 有余量 → 返回 PASS，计数器 +1
    └── 无余量 → 返回 BLOCK
    ↓
Token Client 根据结果决定放行或拒绝
```

**通信协议**：Token Client 和 Token Server 之间通过 Netty TCP 长连接通信，延迟极低（通常 < 1ms）。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/集群流量控制#集群流控的设计

---

### 知识点 3：嵌入模式 vs 独立模式

**一句话概括**：嵌入模式让某个应用实例兼任 Token Server，独立模式单独部署一个 Token Server 进程。

#### 嵌入模式（Embedded）

某个应用实例同时充当 Token Server 和 Token Client。

```
实例 A（Token Server + Token Client）
实例 B（Token Client）
实例 C（Token Client）

优点：不需要额外部署，资源节省
缺点：Token Server 实例承担额外负载；Token Server 实例重启时需要重新选主
```

**切换为 Token Server**：
```java
// 将当前实例切换为 Token Server 模式
ClusterStateManager.applyState(ClusterStateManager.CLUSTER_SERVER);

// 切换回 Token Client 模式
ClusterStateManager.applyState(ClusterStateManager.CLUSTER_CLIENT);
```

#### 独立模式（Alone）

单独部署一个 Token Server 进程，不承担业务流量。

```
Token Server（独立进程，只处理令牌请求）
    ↑
实例 A（Token Client）
实例 B（Token Client）
实例 C（Token Client）

优点：Token Server 稳定，不受业务流量影响
缺点：需要额外部署和维护一个进程
```

**生产建议**：流量较大的场景用独立模式，小规模用嵌入模式。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/集群流量控制#集群流控的实现

---

### 知识点 4：集群限流规则配置

**一句话概括**：集群限流规则在普通流控规则基础上，开启 `clusterMode=true` 并配置 `ClusterFlowConfig`。

**规则配置**：
```java
FlowRule rule = new FlowRule("queryOrder");
rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
rule.setCount(300);          // 集群总 QPS 阈值
rule.setClusterMode(true);   // 开启集群模式

ClusterFlowConfig clusterConfig = new ClusterFlowConfig();
clusterConfig.setFlowId(1001L);          // 全局唯一规则 ID（集群内所有实例要一致）
clusterConfig.setThresholdType(ClusterRuleConstant.FLOW_THRESHOLD_GLOBAL); // 全局阈值
clusterConfig.setFallbackToLocalWhenFail(true); // Token Server 不可用时降级到本地限流
rule.setClusterConfig(clusterConfig);

FlowRuleManager.loadRules(Collections.singletonList(rule));
```

**Token Server 端配置**：
```java
// Token Server 需要知道哪些命名空间（应用）的规则要管理
ClusterFlowRuleManager.setPropertySupplier(namespace -> {
    // 返回该命名空间的规则属性（通常从配置中心读取）
    return new SentinelProperty<>();
});
```

**关键点**：集群规则的 `flowId` 必须全局唯一，所有实例的同一条规则要用相同的 `flowId`，否则 Token Server 无法正确聚合。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/集群流量控制#集群流控规则

---

### 知识点 5：集群限流的降级策略

**一句话概括**：Token Server 不可用时，不能让所有请求都通过（无保护），也不能全部拒绝（服务不可用），要降级到本地限流。

**降级策略**：

| 策略 | 含义 | 配置 |
|------|------|------|
| 降级到本地限流 | Token Server 不可用时，按本地单机阈值限流 | `fallbackToLocalWhenFail=true` |
| 直接通过 | Token Server 不可用时，所有请求放行 | `fallbackToLocalWhenFail=false`（不推荐） |

**本地阈值计算**：
```
本地阈值 = 集群总阈值 / 实例数

例如：集群总 QPS=300，3 个实例
本地降级阈值 = 300 / 3 = 100（每个实例 100 QPS）
```

**配置本地降级阈值**：
```java
ClusterFlowConfig clusterConfig = new ClusterFlowConfig();
clusterConfig.setFallbackToLocalWhenFail(true);
// 本地降级阈值比例（相对于集群阈值）
// 如果不设置，Sentinel 会用 count / 预估实例数 自动计算
clusterConfig.setSampleCount(10);
```

**Token Server 不可用的判断**：
- Token Client 连接 Token Server 超时（默认 20ms）
- Token Server 返回错误响应
- Token Client 与 Token Server 连接断开

**官方文档**：https://github.com/alibaba/Sentinel/wiki/集群流量控制#降级策略

---

## Demo

见 `demos/demo_week8_1.java` — 演示集群限流规则配置和 Token Client 初始化。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 解释单机限流在多实例场景下的问题
- [ ] 画出 Token Server / Token Client 的架构图
- [ ] 区分嵌入模式和独立模式的适用场景
- [ ] 配置集群限流规则并设置降级策略

## 完成打标
- [ ] Week 8 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过
