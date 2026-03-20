# Week 5：系统自适应保护与授权规则

> 所属阶段：阶段二 · 进阶（本阶段共 3 个单元，这是第 2 个）

## 学习目标

完成本单元后你应该能：
- 理解系统保护规则的五个维度
- 理解 BBR 算法思想在系统保护中的应用
- 配置授权规则实现黑白名单流控
- 自定义 RequestOriginParser 解析请求来源

---

## 知识点列表

- [ ] 系统保护规则：Load、CPU、RT、QPS、线程数
- [ ] 自适应保护的原理（BBR 算法思想）
- [ ] 授权规则：黑白名单流控
- [ ] RequestOriginParser 自定义来源解析
- [ ] 多维度规则组合使用

---

## 知识点讲解

### 知识点 1：系统保护规则五个维度

**一句话概括**：系统保护是从整机视角保护服务，防止系统过载崩溃，是最后一道防线。

**五个维度**：

| 维度 | 字段 | 含义 | 适用场景 |
|------|------|------|----------|
| Load | `highestSystemLoad` | 系统 load1（1分钟平均负载） | Linux 系统，CPU 密集型 |
| CPU 使用率 | `highestCpuUsage` | CPU 使用率（0~1） | 通用，推荐优先使用 |
| 平均 RT | `avgRt` | 所有入口资源的平均响应时间（ms） | 接口响应时间敏感 |
| 入口 QPS | `qps` | 所有入口资源的总 QPS | 简单粗暴的总量控制 |
| 并发线程数 | `maxThread` | 处理请求的线程数 | 线程池资源保护 |

**逻辑关系图**：
```
所有入口请求
      ↓
┌─────────────────────────────┐
│        SystemSlot           │
│  检查 Load / CPU / RT /     │
│  QPS / 线程数 任一超阈值     │
└─────────────────────────────┘
      ↓ 超过任一阈值
  SystemBlockException（拒绝）
      ↓ 全部通过
  继续执行后续 Slot
```

**常见坑**：
- Load 维度只在 Linux 上有效，macOS/Windows 上不生效。
- 系统保护是全局的，影响所有入口资源，配置要保守。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/系统自适应限流

---

### 知识点 2：自适应保护的原理（BBR 算法思想）

**一句话概括**：Sentinel 借鉴 TCP BBR 拥塞控制思想，根据系统当前吞吐量动态判断是否过载。

**BBR 核心思想**：
```
理想状态：吞吐量最大 且 延迟最低
过载信号：延迟开始上升（队列积压）

BBR 做法：
- 持续探测最大带宽（maxBandwidth）
- 持续探测最小延迟（minRTT）
- 当实际延迟 > minRTT 时，说明开始积压，主动降速
```

**Sentinel 的应用**：
```
maxQps = 历史最高 QPS（系统能处理的最大吞吐）
minRt  = 历史最低 RT（系统最快响应时间）

当前系统容量 = maxQps × minRt / 1000

如果当前并发线程数 > 系统容量，说明系统过载，触发保护
```

**类比说明**：
> 就像水管的流量控制。水管最大流量是固定的（maxQps），水在管里流动的时间是固定的（minRt）。如果管里的水量（并发线程）超过了水管容量，就说明堵了，要限流。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/系统自适应限流#原理

---

### 知识点 3：授权规则——黑白名单流控

**一句话概括**：授权规则根据请求来源（调用方）决定是否放行，白名单只允许指定来源，黑名单拒绝指定来源。

**两种模式**：

| 模式 | 含义 |
|------|------|
| 白名单（AUTHORITY_WHITE） | 只有在名单中的来源才能访问 |
| 黑名单（AUTHORITY_BLACK） | 在名单中的来源被拒绝，其他放行 |

**配置示例**：
```java
AuthorityRule rule = new AuthorityRule();
rule.setResource("sensitiveApi");
// 白名单模式：只允许 internal-service 和 admin 访问
rule.setStrategy(RuleConstant.AUTHORITY_WHITE);
rule.setLimitApp("internal-service,admin"); // 逗号分隔
AuthorityRuleManager.loadRules(Collections.singletonList(rule));
```

**官方文档**：https://github.com/alibaba/Sentinel/wiki/黑白名单控制

---

### 知识点 4：RequestOriginParser 自定义来源解析

**一句话概括**：Sentinel 需要知道请求来自哪里，你得告诉它怎么从请求中提取来源标识。

**默认行为**：Sentinel 默认从请求头 `S-user` 中读取来源，大多数场景需要自定义。

**自定义实现**：
```java
@Component
public class MyRequestOriginParser implements RequestOriginParser {
    @Override
    public String parseOrigin(HttpServletRequest request) {
        // 从请求头中读取服务名（微服务间调用时由调用方设置）
        String origin = request.getHeader("X-Service-Name");
        if (origin == null || origin.isEmpty()) {
            // 也可以从 token、IP 等维度解析
            origin = request.getRemoteAddr();
        }
        return origin;
    }
}
```

**调用方设置来源**（Feign 拦截器示例）：
```java
@Component
public class SentinelOriginInterceptor implements RequestInterceptor {
    @Override
    public void apply(RequestTemplate template) {
        // 在请求头中注入当前服务名
        template.header("X-Service-Name", "order-service");
    }
}
```

**常见坑**：
- `RequestOriginParser` 只对 Web 请求（HTTP）有效，RPC 调用需要在 Feign/Dubbo 拦截器中手动设置。
- 来源字符串区分大小写，`limitApp` 配置要和实际来源完全一致。

**官方文档**：https://github.com/alibaba/Sentinel/wiki/黑白名单控制#来源访问控制规则

---

### 知识点 5：多维度规则组合使用

**一句话概括**：多种规则可以同时生效，Slot Chain 会依次检查，任一规则触发都会拒绝请求。

**规则检查顺序**（Slot Chain 顺序）：
```
请求进入
    ↓
AuthoritySlot  → 授权规则（黑白名单）
    ↓ 通过
SystemSlot     → 系统保护规则
    ↓ 通过
FlowSlot       → 流控规则（含热点参数）
    ↓ 通过
DegradeSlot    → 熔断降级规则
    ↓ 全部通过
执行业务逻辑
```

**实践建议**：
- 系统保护规则作为兜底，阈值设宽松（如 CPU < 80%）
- 接口级流控规则精细化配置
- 熔断规则保护下游依赖
- 授权规则控制访问权限

**官方文档**：https://github.com/alibaba/Sentinel/wiki/Sentinel-核心类解析#processorslotchain

---

## Demo

见 `demos/demo_week5_1.java` — 演示系统保护规则和授权规则的配置。

---

## 本单元小结

掌握了本单元内容，你应该能够：
- [ ] 说出系统保护的五个维度及各自适用场景
- [ ] 解释 BBR 思想在 Sentinel 中的应用
- [ ] 配置黑白名单授权规则
- [ ] 实现自定义 RequestOriginParser

## 完成打标
- [ ] Week 5 学习完成
- [ ] Demo 全部运行通过
- [ ] 小结自测通过
